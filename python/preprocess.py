"""
Construye el arreglo numerico int[] labels (data/labels_array.npy) a partir de
data/massive_es_train.csv. NO modifica el texto ni el CSV: el modelo
distilbert-base-multilingual-cased es "cased", y train_model.py y
export_predictions.py usan el texto original.
"""
import pandas as pd
import numpy as np
import os

print("1. Cargando el dataset CSV...")
df = pd.read_csv("data/massive_es_train.csv")

print("2. Validando muestras (sin modificar el texto)...")
faltantes = {"utt", "intent"} - set(df.columns)
if faltantes:
    raise ValueError(f"Faltan columnas en el CSV: {faltantes}")
vacias = int((df["utt"].isna() | (df["utt"].astype(str).str.strip() == "")).sum())
if vacias > 0:
    print(f"   Aviso: {vacias} muestras con texto vacio")

print("3. Generando el arreglo numerico de etiquetas (int[] labels)...")
unique_intents = df["intent"].unique()
intent2id = {intent: idx for idx, intent in enumerate(unique_intents)}
labels_array = np.array([intent2id[intent] for intent in df["intent"]], dtype=int)

print(f"-> Total de muestras: {len(df)}")
print(f"-> Clases (intents) unicas: {len(unique_intents)}")
print(f"-> Primeros 5 elementos de int[] labels: {labels_array[:5]}")

os.makedirs("data", exist_ok=True)
np.save("data/labels_array.npy", labels_array)
print("Arreglo de etiquetas guardado en data/labels_array.npy")
