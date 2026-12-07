package miproyecto2026;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.Scanner;

/**
 * Consola interactiva para consultar las estructuras de TransformerDS.
 * Las opciones que se pueden repetir (1, 2, 3, 4, 5, 6, 8 y 9) siguen activas
 * hasta que se pulsa Enter con la entrada vacia; entonces se vuelve al menu.
 */
public class ConsolaInteractiva {

    // Proceso de Python usado por la opcion 9 (se inicia una sola vez).
    private static Process proceso;
    private static BufferedReader lector;
    private static BufferedWriter escritor;
    private static int contadorFrases = 0;

    public static void main(String[] args) throws IOException {
        Path trainCsv = Paths.get("data/massive_es_train.csv");
        Path predCsv = Paths.get("results/predictions.csv");

        RepositorioMuestras repo = new RepositorioMuestras();
        ColaInferencia cola = new ColaInferencia();
        PilaHistorial historial = new PilaHistorial();
        AVLResultados indice = new AVLResultados();

        String[] idsPred = new String[10];
        int nPred = 0;
        String[] idsTrain = new String[10];
        int nTrain = 0;

        if (Files.exists(trainCsv)) {
            List<String> lineasTrain = Files.readAllLines(trainCsv, StandardCharsets.UTF_8);
            for (int i = 1; i < lineasTrain.size(); i++) {
                String linea = lineasTrain.get(i).trim();
                if (linea.isEmpty()) continue;
                String[] f = CsvUtil.parsearLinea(linea);
                if (f.length >= 3 && !repo.existe(f[0])) {
                    repo.insertar(new Muestra(f[0], f[1], f[2]));
                    if (nTrain < idsTrain.length) idsTrain[nTrain++] = f[0];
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
                if (nPred < idsPred.length) idsPred[nPred++] = atendida.getId();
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

        String ejemplosPred = String.join(", ", Arrays.copyOf(idsPred, nPred));
        String ejemplosTrain = String.join(", ", Arrays.copyOf(idsTrain, nTrain));

        Scanner sc = new Scanner(System.in, StandardCharsets.UTF_8.name());
        while (true) {
            System.out.println("\n=== CONSULTA DE ESTRUCTURAS (TransformerDS) ===");
            System.out.println("1. Buscar prediccion por ID en Arbol AVL - O(log n)");
            System.out.println("2. Buscar muestra de entrenamiento por ID en Lista Enlazada - O(n)");
            System.out.println("3. Consultar tope o desapilar historial - Pila LIFO");
            System.out.println("4. Encolar y despachar solicitudes - Cola FIFO");
            System.out.println("5. Consultar metricas de una clase - Matriz 2D");
            System.out.println("6. Listar primeras predicciones con baja confianza - Arreglo 1D");
            System.out.println("7. Ver resumen de todas las estructuras");
            System.out.println("8. Ver ids del AVL en orden (recorrido inorden)");
            System.out.println("9. Clasificar una frase nueva con el modelo (Python)");
            System.out.println("0. Salir");
            System.out.print("Opcion: ");

            if (!sc.hasNextLine()) break;
            String op = sc.nextLine().trim();
            if (op.equals("0")) break;

            try {
                switch (op) {
                    case "1": {
                        System.out.println("El AVL tiene " + indice.cantidad()
                                + " predicciones (las de validation y las frases que clasifiques). Ejemplos de ids: "
                                + ejemplosPred);
                        while (true) {
                            String id = leer(sc, "ID de prediccion");
                            if (id.isEmpty()) break;
                            Prediccion res = indice.buscar(id);
                            if (res == null) {
                                System.out.println("No encontrada en el arbol AVL.");
                            } else {
                                System.out.println("ID: " + res.getSolicitud().getId());
                                System.out.println("Texto: " + res.getSolicitud().getTexto());
                                System.out.println("Intent real: " + res.getIntentReal()
                                        + " | Intent predicha: " + res.getIntent()
                                        + " | Score: " + res.getScore());
                            }
                        }
                        break;
                    }
                    case "2": {
                        System.out.println("La lista enlazada tiene " + repo.cantidad()
                                + " muestras de entrenamiento. Ejemplos de ids: " + ejemplosTrain);
                        while (true) {
                            String id = leer(sc, "ID de muestra train");
                            if (id.isEmpty()) break;
                            Muestra m = repo.buscar(id);
                            System.out.println(m == null ? "No encontrada en la lista enlazada." : m);
                        }
                        break;
                    }
                    case "3": {
                        if (historial.estaVacia()) {
                            System.out.println("La pila de historial esta vacia.");
                            break;
                        }
                        while (!historial.estaVacia()) {
                            System.out.println("Tope actual (" + historial.cantidad() + " elementos): " + historial.tope());
                            String r3 = leer(sc, "Escribe s para desapilar y ver el siguiente");
                            if (!r3.equalsIgnoreCase("s")) break;
                            System.out.println("Desapilado: " + historial.desapilar());
                        }
                        if (historial.estaVacia()) System.out.println("La pila quedo vacia.");
                        break;
                    }
                    case "4": {
                        int pend = 0;
                        System.out.println("Cola FIFO: e = encolar, d = despachar el primero, t = despachar todas.");
                        while (true) {
                            String a = leer(sc, "Accion (e/d/t)").toLowerCase();
                            if (a.isEmpty()) break;
                            if (a.equals("e")) {
                                String id4 = pedir(sc, "ID de solicitud: ");
                                String tx4 = pedir(sc, "Texto del comando: ");
                                try {
                                    cola.encolar(new Solicitud(id4, tx4));
                                    pend++;
                                    System.out.println("Encolada. Pendientes: " + pend + " | Frente: " + cola.frente());
                                } catch (IllegalArgumentException e) {
                                    System.out.println("Datos invalidos: " + e.getMessage());
                                }
                            } else if (a.equals("d")) {
                                if (cola.estaVacia()) {
                                    System.out.println("La cola esta vacia.");
                                } else {
                                    System.out.println("Despachada (FIFO): " + cola.desencolar());
                                    pend--;
                                }
                            } else if (a.equals("t")) {
                                if (cola.estaVacia()) {
                                    System.out.println("La cola esta vacia.");
                                }
                                while (!cola.estaVacia()) {
                                    System.out.println("Despachada (FIFO): " + cola.desencolar());
                                    pend--;
                                }
                            } else {
                                System.out.println("Accion no valida. Usa e, d o t.");
                            }
                        }
                        if (!cola.estaVacia()) {
                            System.out.println("Quedaban pendientes; se despachan en orden FIFO:");
                            while (!cola.estaVacia()) System.out.println("  " + cola.desencolar());
                        }
                        break;
                    }
                    case "5": {
                        while (true) {
                            String clase = leer(sc, "Numero de clase (ej. 12, 13, 45, 50)");
                            if (clase.isEmpty()) break;
                            int idx = matriz.indiceDe(clase);
                            if (idx < 0) {
                                System.out.println("Clase no encontrada.");
                            } else {
                                System.out.printf("Clase %s -> Soporte: %d | Precision: %.4f | Recall: %.4f | F1: %.4f%n",
                                        clase, matriz.soporte(idx), matriz.precision(idx),
                                        matriz.recall(idx), matriz.f1(idx));
                            }
                        }
                        break;
                    }
                    case "6": {
                        while (true) {
                            String txt = leer(sc, "Umbral de confianza (ej. 0.5)");
                            if (txt.isEmpty()) break;
                            double umbral;
                            try {
                                umbral = Double.parseDouble(txt);
                            } catch (NumberFormatException e) {
                                System.out.println("Umbral invalido.");
                                continue;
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
                        }
                        break;
                    }
                    case "7": {
                        System.out.println("Lista enlazada (train): " + repo.cantidad() + " muestras");
                        System.out.println("Pila historial: " + historial.cantidad() + " elementos");
                        System.out.println("Arbol AVL: " + indice.cantidad() + " nodos | Altura: " + indice.altura()
                                + " | Rotaciones: " + indice.getRotaciones() + " | Valido: " + indice.esAVLValido());
                        System.out.printf("Matriz 2D: %d registros | %d clases | Accuracy: %.4f | F1 macro: %.4f%n",
                                matriz.total(), matriz.clases(), matriz.accuracy(), matriz.f1Macro());
                        break;
                    }
                    case "8": {
                        String[] orden = indice.ids();
                        if (orden.length == 0) {
                            System.out.println("El arbol esta vacio.");
                            break;
                        }
                        int pagina = 15;
                        int desde = 0;
                        System.out.println("El orden es alfabetico (String.compareTo): \"10\" va antes que \"2\".");
                        while (desde < orden.length) {
                            int hasta = Math.min(desde + pagina, orden.length);
                            System.out.println("Ids " + (desde + 1) + " a " + hasta + " de " + orden.length + " (inorden):");
                            for (int i = desde; i < hasta; i++) {
                                Prediccion x = indice.buscar(orden[i]);
                                System.out.println("  " + orden[i] + " -> real=" + x.getIntentReal()
                                        + ", pred=" + x.getIntent());
                            }
                            desde = hasta;
                            if (desde >= orden.length) {
                                System.out.println("Fin de la lista.");
                                break;
                            }
                            String mas = leer(sc, "Escribe s para ver los siguientes " + pagina);
                            if (!mas.equalsIgnoreCase("s")) break;
                        }
                        break;
                    }
                    case "9": {
                        if (!iniciarModelo()) break;
                        System.out.println("Cada frase se encola, se clasifica y se guarda en la pila y en el AVL.");
                        while (true) {
                            String frase = leer(sc, "Escribe una frase");
                            if (frase.isEmpty()) break;
                            try {
                                String[] resp = consultarModelo(frase);
                                if (resp == null) {
                                    System.out.println("El proceso de Python se cerro. Elige la opcion 9 para reiniciarlo.");
                                    cerrarModelo();
                                    break;
                                }
                                if (!resp[0].equals("RESP") || resp.length < 4) {
                                    System.out.println("El modelo no devolvio una prediccion"
                                            + (resp.length > 1 ? ": " + resp[1] : "."));
                                    continue;
                                }
                                double scoreFrase = Double.parseDouble(resp[2]);
                                contadorFrases++;
                                String idFrase = "u" + contadorFrases;
                                cola.encolar(new Solicitud(idFrase, frase));
                                Solicitud atendidaFrase = cola.desencolar();
                                Prediccion nueva = new Prediccion(atendidaFrase, resp[1], scoreFrase, "(sin etiqueta)");
                                indice.insertar(nueva);
                                historial.apilar(nueva);
                                System.out.printf("Intencion predicha: %s (%s) | confianza: %.4f%n",
                                        resp[1], resp[3], scoreFrase);
                                System.out.println("Cola: encolada y despachada (FIFO). Vacia: " + cola.estaVacia());
                                System.out.println("Historial (pila): " + historial.cantidad()
                                        + " elementos | tope = " + historial.tope());
                                System.out.println("Indice AVL: " + indice.cantidad() + " nodos | guardada con id \""
                                        + idFrase + "\" (buscala en la opcion 1)");
                            } catch (IOException | NumberFormatException e) {
                                System.out.println("Fallo la consulta al modelo: " + e.getMessage());
                                cerrarModelo();
                                break;
                            }
                        }
                        break;
                    }
                    default:
                        System.out.println("Opcion no valida.");
                }
            } catch (IllegalArgumentException | IllegalStateException e) {
                System.out.println("Error: " + e.getMessage());
            }
        }
        cerrarModelo();
    }

    // ---------- entrada por teclado ----------

    /** Pide un dato; una linea vacia significa "volver al menu". */
    private static String leer(Scanner sc, String mensaje) {
        System.out.print(mensaje + " (Enter = volver al menu): ");
        return sc.hasNextLine() ? sc.nextLine().trim() : "";
    }

    /** Pide un dato dentro de una accion en curso (sin la indicacion de volver). */
    private static String pedir(Scanner sc, String mensaje) {
        System.out.print(mensaje);
        return sc.hasNextLine() ? sc.nextLine().trim() : "";
    }

    // ---------- modelo de Python (opcion 9) ----------

    private static String rutaPython() {
        String env = System.getenv("PYTHON_EXE");
        if (env != null && !env.isEmpty()) return env;
        String[] candidatos = {"venv/Scripts/python.exe", ".venv/Scripts/python.exe"};
        for (String c : candidatos) {
            if (Files.exists(Paths.get(c))) return Paths.get(c).toAbsolutePath().toString();
        }
        return "python";
    }

    private static boolean iniciarModelo() {
        if (proceso != null && proceso.isAlive()) return true;
        try {
            System.out.println("Cargando el modelo con " + rutaPython() + " (puede tardar unos segundos)...");
            ProcessBuilder pb = new ProcessBuilder(rutaPython(), "python/predict_cli.py");
            pb.redirectError(ProcessBuilder.Redirect.INHERIT);
            pb.environment().put("PYTHONIOENCODING", "utf-8");
            proceso = pb.start();
            lector = new BufferedReader(new InputStreamReader(proceso.getInputStream(), StandardCharsets.UTF_8));
            escritor = new BufferedWriter(new OutputStreamWriter(proceso.getOutputStream(), StandardCharsets.UTF_8));
            String linea;
            while ((linea = lector.readLine()) != null) {
                if (linea.startsWith("LISTO")) return true;
                if (linea.startsWith("ERROR|")) {
                    System.out.println("Python: " + linea.substring(6));
                    break;
                }
            }
            System.out.println("No se pudo iniciar el modelo.");
        } catch (IOException e) {
            System.out.println("No se pudo ejecutar Python: " + e.getMessage());
        }
        cerrarModelo();
        return false;
    }

    private static String[] consultarModelo(String frase) throws IOException {
        escritor.write(frase.replace('\n', ' ').replace('\r', ' '));
        escritor.newLine();
        escritor.flush();
        String linea;
        while ((linea = lector.readLine()) != null) {
            if (linea.startsWith("RESP|") || linea.startsWith("ERROR|")) {
                return linea.split("\\|", 4);
            }
        }
        return null;
    }

    private static void cerrarModelo() {
        if (proceso == null) return;
        try {
            escritor.write("SALIR");
            escritor.newLine();
            escritor.flush();
        } catch (IOException e) {
            // el proceso ya estaba cerrado
        }
        proceso.destroy();
        proceso = null;
    }

    private static int agregarUnico(String[] arr, int k, String val) {
        for (int i = 0; i < k; i++) {
            if (arr[i].equals(val)) return k;
        }
        arr[k] = val;
        return k + 1;
    }
}
