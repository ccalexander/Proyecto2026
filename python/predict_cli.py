"""
Clasificador de intenciones por linea, pensado para la consola Java (opcion 9).

Carga el modelo UNA vez y luego responde una frase por linea, sin volver a
cargarlo. Usa el mismo mapeo intent <-> id y el mismo checkpoint que
export_predictions.py, asi que las predicciones son comparables.

Protocolo (stdin/stdout, UTF-8):
  - Al terminar de cargar el modelo imprime:   LISTO
  - Por cada linea de texto recibida responde: RESP|<intent>|<score>|<nombre>
  - Si algo falla responde:                    ERROR|<mensaje>
  - Con la linea SALIR (o al cerrarse stdin) el programa termina.
Todo lo demas (avisos de las librerias) se desvia a stderr.

Uso manual (desde la raiz del proyecto, para probarlo sin Java):
    python python/predict_cli.py
"""
import os
import sys

# El protocolo viaja por stdout; cualquier print de una libreria va a stderr.
_salida = sys.stdout
sys.stdout = sys.stderr


def enviar(linea):
    _salida.write(linea + "\n")
    _salida.flush()


def fallar(mensaje):
    enviar("ERROR|" + mensaje.replace("\n", " "))
    sys.exit(1)


try:
    sys.stdin.reconfigure(encoding="utf-8")
    _salida.reconfigure(encoding="utf-8")
except Exception:
    pass

try:
    import pandas as pd
    import torch
    from transformers import AutoModelForSequenceClassification, AutoTokenizer
except ImportError as e:
    fallar(f"Falta una libreria de Python: {e}")

MODEL_NAME = "distilbert-base-multilingual-cased"
MODEL_DIR = "models/intent_classifier"
TRAIN_CSV = "data/massive_es_train.csv"

if not os.path.exists(TRAIN_CSV):
    fallar(f"No existe {TRAIN_CSV}. Ejecuta el programa desde la raiz del proyecto.")
if not os.path.isdir(MODEL_DIR):
    fallar(f"No existe {MODEL_DIR}. Ejecuta primero train_model.py.")

try:
    # Mismo mapeo que preprocess.py y export_predictions.py (orden de aparicion).
    train = pd.read_csv(TRAIN_CSV)
    intents = [str(v) for v in train["intent"].unique()]
    id2intent = {i: v for i, v in enumerate(intents)}

    checkpoints = [d for d in os.listdir(MODEL_DIR) if d.startswith("checkpoint-")]
    if not checkpoints:
        fallar("No hay checkpoints en models/intent_classifier.")
    latest = max(checkpoints, key=lambda d: int(d.split("-")[-1]))
    ckpt_path = os.path.join(MODEL_DIR, latest)

    tokenizer = AutoTokenizer.from_pretrained(MODEL_NAME)
    model = AutoModelForSequenceClassification.from_pretrained(ckpt_path)
    model.eval()
except SystemExit:
    raise
except Exception as e:
    fallar(f"No se pudo cargar el modelo: {e}")

# Nombres de las intenciones (opcional): si no se pueden obtener, se muestra solo el numero.
nombres = {}
try:
    from datasets import load_dataset

    ds = load_dataset("AmazonScience/massive", "es-ES", split="validation")
    etiquetas = getattr(ds.features["intent"], "names", None)
    if etiquetas:
        nombres = {str(i): n for i, n in enumerate(etiquetas)}
except Exception:
    nombres = {}

enviar("LISTO")

while True:
    linea = sys.stdin.readline()
    if not linea:
        break
    texto = linea.strip()
    if texto.upper() == "SALIR":
        break
    if not texto:
        enviar("ERROR|frase vacia")
        continue
    try:
        enc = tokenizer([texto], padding=True, truncation=True, max_length=128, return_tensors="pt")
        with torch.no_grad():
            logits = model(**enc).logits
        prob = torch.softmax(logits, dim=-1)
        conf, idx = prob.max(dim=-1)
        intent = id2intent[idx.item()]
        enviar(f"RESP|{intent}|{conf.item():.6f}|{nombres.get(intent, 'sin nombre')}")
    except Exception as e:
        enviar("ERROR|" + str(e).replace("\n", " "))
