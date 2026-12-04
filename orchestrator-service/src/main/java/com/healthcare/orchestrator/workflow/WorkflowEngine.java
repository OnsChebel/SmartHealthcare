package com.healthcare.orchestrator.workflow;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.PriorityBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * File de traitement PRIORISÉE : si plusieurs alertes arrivent en même temps,
 * les CRITIQUES sont traitées avant les HAUTES, puis par ordre d'arrivée.
 * Un thread dédié exécute les workflows ; l'historique des 100 dernières exécutions est conservé.
 */
@Component
public class WorkflowEngine implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(WorkflowEngine.class);
    private static final int HISTORIQUE_MAX = 100;

    private final EmergencyWorkflow workflow;
    private final PriorityBlockingQueue<AlerteRecue> file = new PriorityBlockingQueue<>(50,
            Comparator.comparingInt(AlerteRecue::rang).reversed().thenComparing(AlerteRecue::recueA));
    private final Deque<WorkflowExecution> historique = new ConcurrentLinkedDeque<>();
    private final Set<String> alertesDejaVues = ConcurrentHashMap.newKeySet();
    private volatile boolean actif;
    private Thread worker;

    public WorkflowEngine(EmergencyWorkflow workflow) {
        this.workflow = workflow;
    }

    /** @return false si l'alerte a déjà été reçue (idempotence : pas de double intervention) */
    public boolean soumettre(AlerteRecue alerte) {
        if (!alertesDejaVues.add(alerte.alerteId())) {
            log.info("Alerte {} déjà prise en compte : ignorée", alerte.alerteId());
            return false;
        }
        file.offer(alerte);
        return true;
    }

    /** Exécution synchrone (utilisée par les tests). */
    public WorkflowExecution executerMaintenant(AlerteRecue alerte) {
        alertesDejaVues.add(alerte.alerteId());
        WorkflowExecution wf = workflow.executer(alerte);
        archiver(wf);
        return wf;
    }

    private void boucle() {
        while (actif) {
            try {
                AlerteRecue alerte = file.poll(1, TimeUnit.SECONDS);
                if (alerte != null) {
                    archiver(workflow.executer(alerte));
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (RuntimeException e) {
                log.error("Erreur inattendue dans le moteur de workflow", e);
            }
        }
    }

    private void archiver(WorkflowExecution wf) {
        historique.addFirst(wf);
        while (historique.size() > HISTORIQUE_MAX) {
            historique.pollLast();
        }
    }

    public List<WorkflowExecution> executions() {
        return List.copyOf(historique);
    }

    public Optional<WorkflowExecution> execution(String id) {
        return historique.stream().filter(w -> w.getId().equals(id)).findFirst();
    }

    public int tailleFile() {
        return file.size();
    }

    @Override
    public void start() {
        actif = true;
        worker = new Thread(this::boucle, "workflow-urgence");
        worker.setDaemon(true);
        worker.start();
    }

    @Override
    public void stop() {
        actif = false;
        if (worker != null) {
            worker.interrupt();
        }
    }

    @Override
    public boolean isRunning() {
        return actif;
    }
}
