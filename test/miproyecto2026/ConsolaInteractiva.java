package miproyecto2026;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.Scanner;

public class ConsolaInteractiva {

    public static void main(String[] args) throws IOException {
        Path trainCsv = Paths.get("data/massive_es_train.csv");
        Path predCsv = Paths.get("results/predictions.csv");

        RepositorioMuestras repo = new RepositorioMuestras();
        ColaInferencia cola = new ColaInferencia();
        PilaHistorial historial = new PilaHistorial();
        AVLResultados indice = new AVLResultados();

        if (Files.exists(trainCsv)) {
            List<String> lineasTrain = Files.readAllLines(trainCsv, StandardCharsets.UTF_8);
            for (int i = 1; i < lineasTrain.size(); i++) {
                String linea = lineasTrain.get(i).trim();
                if (linea.isEmpty()) continue;
                String[] f = CsvUtil.parsearLinea(linea);
                if (f.length >= 3 && !repo.existe(f[0])) {
                    repo.insertar(new Muestra(f[0], f[1], f[2]));
                }
            }
        }

        if (!Files.exists(predCsv)) {
            System.out.println("No existe results/predictions.csv. Ejecuta primero export_predictions.py");
            return;
        }

        List<String> lineasPred = Files.readAllLines(predCsv, StandardCharsets.UTF_8);
        String[] tmpEtiquetas = new String[lineasPred.size() * 2];
        int k = 0;

        for (int i = 1; i < lineasPred.size(); i++) {
            String linea = lineasPred.get(i).trim();
            if (linea.isEmpty()) continue;
            String[] f = CsvUtil.parsearLinea(linea);
            if (f.length < 5) continue;
            double score;
            try {
                score = Double.parseDouble(f[4].trim());
            } catch (NumberFormatException e) {
                continue;
            }
            Solicitud s = new Solicitud(f[0], f[1]);
            cola.encolar(s);
            Solicitud atendida = cola.desencolar();
            Prediccion pr = new Prediccion(atendida, f[3], score, f[2]);
            if (!indice.existe(atendida.getId())) {
                indice.insertar(pr);
                historial.apilar(pr);
                k = agregarUnico(tmpEtiquetas, k, f[2]);
                k = agregarUnico(tmpEtiquetas, k, f[3]);
            }
        }

        String[] etiquetas = Arrays.copyOf(tmpEtiquetas, k);
        MatrizConfusion matriz = new MatrizConfusion(etiquetas);
        ResultadosLote lote = new ResultadosLote(indice.cantidad());

        for (int i = 1; i < lineasPred.size(); i++) {
            String linea = lineasPred.get(i).trim();
            if (linea.isEmpty()) continue;
            String[] f = CsvUtil.parsearLinea(linea);
            if (f.length < 5) continue;
            double score;
            try {
                score = Double.parseDouble(f[4].trim());
            } catch (NumberFormatException e) {
                continue;
            }
            int r = matriz.indiceDe(f[2]);
            int p = matriz.indiceDe(f[3]);
            if (r >= 0 && p >= 0) {
                matriz.registrar(r, p);
                lote.agregar(r, p, score);
            }
        }

        Scanner sc = new Scanner(System.in, StandardCharsets.UTF_8.name());
        while (true) {
            System.out.println("\n=== CONSULTA DE ESTRUCTURAS (TransformerDS) ===");
            System.out.println("1. Buscar prediccion por ID en Arbol AVL - O(log n)");
            System.out.println("2. Buscar muestra de entrenamiento por ID en Lista Enlazada - O(n)");
            System.out.println("3. Consultar tope o desapilar historial - Pila LIFO");
            System.out.println("4. Encolar y despachar nueva solicitud - Cola FIFO");
            System.out.println("5. Consultar metricas de una clase - Matriz 2D");
            System.out.println("6. Listar primeras predicciones con baja confianza - Arreglo 1D");
            System.out.println("7. Ver resumen de todas las estructuras");
            System.out.println("0. Salir");
            System.out.print("Opcion: ");

            if (!sc.hasNextLine()) break;
            String op = sc.nextLine().trim();
            if (op.equals("0")) break;
                  
            try {
                switch (op) {
                    case "1":
                        System.out.print("ID de prediccion (ej. 11, 17167): ");
                        String idPred = sc.nextLine().trim();
                        Prediccion res = indice.buscar(idPred);
                        if (res == null) {
                            System.out.println("No encontrada en el arbol AVL.");
                        } else {
                            System.out.println("ID: " + res.getSolicitud().getId());
                            System.out.println("Texto: " + res.getSolicitud().getTexto());
                            System.out.println("Intent real: " + res.getIntentReal()
                                    + " | Intent predicha: " + res.getIntent()
                                    + " | Score: " + res.getScore());
                        }
                        break;
                    case "2":
                        System.out.print("ID de muestra train (ej. 1847): ");
                        String idMuestra = sc.nextLine().trim();
                        Muestra m = repo.buscar(idMuestra);
                        System.out.println(m == null ? "No encontrada en la lista enlazada." : m);
                        break;
                    case "3":
                        if (historial.estaVacia()) {
                            System.out.println("La pila de historial esta vacia.");
                        } else {
                            System.out.println("Tope actual (" + historial.cantidad() + " elementos): " + historial.tope());
                            System.out.print("Desapilar el tope? (s/n): ");
                            if (sc.nextLine().trim().equalsIgnoreCase("s")) {
                                System.out.println("Desapilado: " + historial.desapilar());
                            }
                        }
                        break;
                    case "4":
                        System.out.print("ID de solicitud: ");
                        String nuevoId = sc.nextLine().trim();
                        System.out.print("Texto del comando: ");
                        String texto = sc.nextLine().trim();
                        cola.encolar(new Solicitud(nuevoId, texto));
                        System.out.println("Encolada. Frente en cola: " + cola.frente());
                        System.out.println("Despachada (FIFO): " + cola.desencolar());
                        break;
                    case "5":
                        System.out.print("Numero de clase (ej. 12, 13, 45, 50): ");
                        String clase = sc.nextLine().trim();
                        int idx = matriz.indiceDe(clase);
                        if (idx < 0) {
                            System.out.println("Clase no encontrada.");
                        } else {
                            System.out.printf("Clase %s -> Soporte: %d | Precision: %.4f | Recall: %.4f | F1: %.4f%n",
                                    clase, matriz.soporte(idx), matriz.precision(idx),
                                    matriz.recall(idx), matriz.f1(idx));
                        }
                        break;
                    case "6":
                        System.out.print("Umbral de confianza (ej. 0.5): ");
                        double umbral;
                        try {
                            umbral = Double.parseDouble(sc.nextLine().trim());
                        } catch (NumberFormatException e) {
                            System.out.println("Umbral invalido.");
                            break;
                        }
                        int[] bajos = lote.indicesBajaConfianza(umbral);
                        System.out.println("Total bajo " + umbral + ": " + bajos.length + " predicciones.");
                        int limite = Math.min(5, bajos.length);
                        for (int i = 0; i < limite; i++) {
                            int pos = bajos[i];
                            System.out.printf("  [pos %d] real=%s, pred=%s, score=%.4f%n",
                                    pos, matriz.etiqueta(lote.getReal(pos)),
                                    matriz.etiqueta(lote.getPred(pos)), lote.getScore(pos));
                        }
                        break;
                    case "7":
                        System.out.println("Lista enlazada (train): " + repo.cantidad() + " muestras");
                        System.out.println("Pila historial: " + historial.cantidad() + " elementos");
                        System.out.println("Arbol AVL: " + indice.cantidad() + " nodos | Altura: " + indice.altura()
                                + " | Rotaciones: " + indice.getRotaciones() + " | Valido: " + indice.esAVLValido());
                        System.out.printf("Matriz 2D: %d registros | %d clases | Accuracy: %.4f | F1 macro: %.4f%n",
                                matriz.total(), matriz.clases(), matriz.accuracy(), matriz.f1Macro());
                        break;
                    default:
                        System.out.println("Opcion no valida.");
                }
            }   catch (IllegalArgumentException | IllegalStateException e) {
                    System.out.println("Error: " + e.getMessage());
            }
        }
    }

    private static int agregarUnico(String[] arr, int k, String val) {
        for (int i = 0; i < k; i++) {
            if (arr[i].equals(val)) return k;
        }
        arr[k] = val;
        return k + 1;
    }
}
