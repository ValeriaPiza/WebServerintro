import java.io.*;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

public class Main {

    /*
    si el navegador pide GET /index.html, entonces el servidor buscara www/index.html
     */
    private static final String WEB_ROOT = "web";

    public static void main(String[] args) throws IOException {

        /*
         si el usuario no manda nada, usamos 5000 por defecto
         */
        int port = 5000;

        //si java Main es ejecutado con 8080, entonces args[0] = "8080"
        if (args.length >= 1) {
            port = Integer.parseInt(args[0]);
        }

        // validación
        if (port <= 1024) {
            throw new IllegalArgumentException("El puerto debe ser mayor a 1024");
        }

        // inicio el servidor
        new Main().start(port);
    }

    public void start(int port) throws IOException {

        /*
        serverSocket objeto que espera conexiones
         */
        ServerSocket serverSocket = new ServerSocket(port);

        System.out.println("Servidor escuchando en puerto " + port);

        /*
         while(true): nunca se apague, siempre siga esperando clientes
         */
        while (true) {

            System.out.println("Waiting for connection...");

            /*
                accept() queda BLOQUEADO esperando a que un cliente se conecte
                para entonces accept() devolver un socket.
             */
            Socket socket = serverSocket.accept();

            System.out.println("Connected to the server: " + socket.getRemoteSocketAddress());

            /*
            por cada conexión new Thread(...).start()
            lo que permite atender a cada uno al mismo tiempo
             */
            new Thread(() -> handleClient(socket)).start();
        }
    }

    /*
            este metodo atiende a UN cliente.

            - lee lo que el navegador pide
            - imprime request line y headers
            - busca el archivo solicitado
            - responde con HTTP válido
         */
    private void handleClient(Socket socket) {

        /*
            try-with-resources hace que all se cierre automaticamente:
            - socket
            - InputStream
            - OutputStream
            - BufferedReader
         */
        try (Socket s = socket;
             InputStream is = s.getInputStream();
             OutputStream os = s.getOutputStream();
             BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.US_ASCII))) {

            /*
                la request line es la primera línea que manda el navegador
                GET / HTTP/1.1 o GET /index.html HTTP/1.0
             */
            String requestLine = br.readLine();

            // si no llega nada, no hacemos nada
            if (requestLine == null || requestLine.isEmpty()) return;

            System.out.println(requestLine);

            /*
                despues de la request line, estan los headers
                host: localhost:5000
                user-Agent: Chrome...
                accept: text/html...
                se terminan cuando llega una línea vacía.
             */
            String line;
            while ((line = br.readLine()) != null && !line.isEmpty()) {
                System.out.println(line);
            }

            String[] parts = requestLine.split("\\s+");

            // deben haber 3 partes(method:get, path:index.html, version: http/1.0, sino la peticion esta mal
            if (parts.length < 3) {
                sendResponse(os, "400 Bad Request", "text/html",
                        "<h1>400 Bad Request</h1>".getBytes(StandardCharsets.UTF_8));
                return;
            }

            String method = parts[0];
            String path = parts[1];
            if (!method.equals("GET")) {
                sendResponse(os, "405 Method Not Allowed", "text/html",
                        "<h1>405 Method Not Allowed</h1>".getBytes(StandardCharsets.UTF_8));
                return;
            }

            if (path.equals("/")) path = "/index.html";

            int q = path.indexOf('?');
            if (q != -1) path = path.substring(0, q);

            if (path.contains("..")) {
                sendResponse(os, "403 Forbidden", "text/html",
                        "<h1>403 Forbidden</h1>".getBytes(StandardCharsets.UTF_8));
                return;
            }

            File file = new File(WEB_ROOT + path);

            if (!file.exists() || file.isDirectory()) {

                File notFoundFile = new File(WEB_ROOT + File.separator + "404.html");

                // si existe 404.html lo enviamos, si no uno basico
                byte[] body = notFoundFile.exists()
                        ? readAllBytes(notFoundFile)
                        : "<h1>404 Not Found</h1>".getBytes(StandardCharsets.UTF_8);

                sendResponse(os, "404 Not Found", "text/html", body);
                return;
            }

            //Leemos el archivo y lo mandamos
            byte[] body = readAllBytes(file);

            //determinamos el mime
            String mime = getMimeType(file.getName());

            sendResponse(os, "200 OK", mime, body);

        } catch (IOException e) {
            System.err.println("Error with client: " + e.getMessage());
        }
    }

    private static void sendResponse(OutputStream os, String status, String contentType, byte[] body) throws IOException {
        //respuesta http valida
        String headers =
                "HTTP/1.0 " + status + "\r\n" +
                        "Content-Type: " + contentType + "\r\n" +
                        "Content-Length: " + body.length + "\r\n" +
                        "Connection: close\r\n" +
                        "\r\n";


        os.write(headers.getBytes(StandardCharsets.US_ASCII));
        os.write(body);
        os.flush();
    }

    private static String getMimeType(String filename) {

        //esto le dice al navegador que tipo de contenido es

        String name = filename.toLowerCase();

        if (name.endsWith(".html") || name.endsWith(".htm")) return "text/html";
        if (name.endsWith(".jpg") || name.endsWith(".jpeg")) return "image/jpeg";
        if (name.endsWith(".gif")) return "image/gif";

        // si no sabemos que es, mandamos generico
        return "application/octet-stream";
    }

    private static byte[] readAllBytes(File file) throws IOException {

        /*
           leemos el archivo en bytes (html: texto, imagenes: binario)
           no usamos BufferedWriter
         */

        try (FileInputStream fis = new FileInputStream(file);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {

            byte[] buffer = new byte[4096];
            int n;

            // mientras haya datos, seguimos leyendo
            while ((n = fis.read(buffer)) != -1) {
                bos.write(buffer, 0, n);
            }

            // retornamos todos los bytes del archivo
            return bos.toByteArray();
        }
    }
}