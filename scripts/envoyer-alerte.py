#!/usr/bin/env python3
"""Envoie le fichier passé en argument par e-mail (SMTP SSL), sujet dans ALERT_SUBJECT.

  envoyer-alerte.py [--config fichier] message.txt

Variables : ALERT_EMAIL (destinataire), ALERT_SMTP_USER, ALERT_SMTP_PASSWORD,
ALERT_SMTP_HOST (défaut smtp.gmail.com), ALERT_SMTP_PORT (défaut 465). Avec --config, elles
sont lues dans un fichier de lignes CLE=valeur (lu tel quel, jamais exécuté par un shell).
"""
import os
import smtplib
import sys
from email.message import EmailMessage


def charger_config(chemin: str) -> None:
    with open(chemin, encoding="utf-8") as fichier:
        for ligne in fichier:
            cle, separateur, valeur = ligne.rstrip("\n").partition("=")
            if separateur and cle.startswith("ALERT_"):
                os.environ[cle] = valeur


def main() -> None:
    arguments = sys.argv[1:]
    if len(arguments) == 3 and arguments[0] == "--config":
        charger_config(arguments[1])
        arguments = arguments[2:]
    if len(arguments) != 1:
        sys.exit("usage : envoyer-alerte.py [--config fichier] message.txt")
    with open(arguments[0], encoding="utf-8") as fichier:
        corps = fichier.read()
    message = EmailMessage()
    message["Subject"] = os.environ["ALERT_SUBJECT"]
    message["From"] = os.environ["ALERT_SMTP_USER"]
    message["To"] = os.environ["ALERT_EMAIL"]
    message.set_content(corps)
    hote = os.environ.get("ALERT_SMTP_HOST") or "smtp.gmail.com"
    port = int(os.environ.get("ALERT_SMTP_PORT") or "465")
    with smtplib.SMTP_SSL(hote, port, timeout=30) as smtp:
        smtp.login(os.environ["ALERT_SMTP_USER"], os.environ["ALERT_SMTP_PASSWORD"])
        smtp.send_message(message)


if __name__ == "__main__":
    main()
