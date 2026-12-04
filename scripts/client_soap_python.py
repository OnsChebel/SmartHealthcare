"""
Preuve d'INTEROPERABILITE : un client SOAP écrit en Python (bibliothèque zeep) consomme
le service SOAP Java uniquement à partir de son WSDL (aucun code partagé).

    pip install zeep
    python scripts/client_soap_python.py                 # service direct : http://localhost:8081/ws/insurance.wsdl
"""
import sys

from zeep import Client
from zeep.exceptions import Fault

WSDL = sys.argv[1] if len(sys.argv) > 1 else "http://localhost:8081/ws/insurance.wsdl"

client = Client(WSDL)
print("Opérations découvertes dans le WSDL :", sorted(client.service._binding._operations.keys()))

droits = client.service.verifierDroitsCNAM(patientId="P001", codeVignetteCNAM="CNAM-1001-2026", lettreCleActe="C")
print("verifierDroitsCNAM(P001) ->", droits.statutCouverture, droits.tauxRemboursement, "%")

droits = client.service.verifierDroitsCNAM(patientId="P003", codeVignetteCNAM="CNAM-1003-2024", lettreCleActe="C")
print("verifierDroitsCNAM(P003) ->", droits.statutCouverture, "-", droits.message)

try:
    client.service.consulterDossierPatient(patientId="P999")
except Fault as f:
    print("SOAP Fault attendu ->", f.code, "|", f.message)
