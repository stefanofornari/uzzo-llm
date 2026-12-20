/*
 * Copyright 2026 the original author or authors from the Uzzo LLM project
 * (https://github.com/stefanofornari/uzzo-llm).
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package ste.llm.tools.jgit;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.zip.GZIPInputStream;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManagerFactory;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.storage.file.FileRepositoryBuilder;
import org.eclipse.jgit.transport.PacketLineOut;
import org.eclipse.jgit.transport.ReceivePack;
import org.eclipse.jgit.transport.RefAdvertiser.PacketLineOutRefAdvertiser;
import org.eclipse.jgit.transport.UploadPack;

/**
 * Minimal git smart HTTPS server on the loopback interface, with a self-signed
 * certificate. Repositories are the bare directories under the given root.
 * A path starting with "/moved/" is answered with a redirect.
 */
class GitHttpsServer implements AutoCloseable {

    private static final String PASSWORD = "changeit";

    final List<String> requests = new CopyOnWriteArrayList<>();

    private final HttpsServer server;
    private final Path root;
    private final SSLSocketFactory originalFactory;
    private volatile String requiredAuthorization;

    GitHttpsServer(final Path root) throws Exception {
        this.root = root;
        final Path store = root.resolve("test.p12");
        final Process keytool = new ProcessBuilder(
            Path.of(System.getProperty("java.home"), "bin", "keytool").toString(),
            "-genkeypair", "-keyalg", "RSA", "-keysize", "2048", "-alias", "test",
            "-dname", "CN=localhost", "-ext", "SAN=dns:localhost,ip:127.0.0.1",
            "-storetype", "PKCS12", "-keystore", store.toString(),
            "-storepass", PASSWORD, "-validity", "2")
            .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        if (keytool.waitFor() != 0) {
            throw new IllegalStateException("keytool failed");
        }

        final KeyStore keys = KeyStore.getInstance("PKCS12");
        try (InputStream in = Files.newInputStream(store)) {
            keys.load(in, PASSWORD.toCharArray());
        }
        final KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        kmf.init(keys, PASSWORD.toCharArray());
        final TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        tmf.init(keys);
        final SSLContext context = SSLContext.getInstance("TLS");
        context.init(kmf.getKeyManagers(), tmf.getTrustManagers(), null);

        originalFactory = HttpsURLConnection.getDefaultSSLSocketFactory();
        HttpsURLConnection.setDefaultSSLSocketFactory(context.getSocketFactory());

        server = HttpsServer.create(new InetSocketAddress(InetAddress.getByName("localhost"), 0), 0);
        server.setHttpsConfigurator(new HttpsConfigurator(context));
        server.createContext("/", this::handle);
        server.start();
    }

    String url(final String repository) {
        return "https://localhost:" + server.getAddress().getPort() + "/" + repository;
    }

    void requireCredentials(final String user, final String password) {
        requiredAuthorization = "Basic " + Base64.getEncoder()
            .encodeToString((user + ":" + password).getBytes(StandardCharsets.UTF_8));
    }

    /** makes the client no longer trust the certificate of this server */
    void distrust() {
        HttpsURLConnection.setDefaultSSLSocketFactory(originalFactory);
    }

    @Override
    public void close() {
        server.stop(0);
        HttpsURLConnection.setDefaultSSLSocketFactory(originalFactory);
    }

    private void handle(final HttpExchange exchange) throws IOException {
        try (exchange) {
            final String path = exchange.getRequestURI().getPath();
            requests.add(path);

            if (path.startsWith("/moved/")) {
                exchange.getResponseHeaders().add("Location",
                    url(exchange.getRequestURI().toString().substring("/moved/".length())));
                exchange.sendResponseHeaders(301, -1);
                return;
            }
            if (requiredAuthorization != null
                && !requiredAuthorization.equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
                exchange.getResponseHeaders().add("WWW-Authenticate", "Basic realm=\"test\"");
                exchange.sendResponseHeaders(401, -1);
                return;
            }

            final boolean advertisement = path.endsWith("/info/refs");
            final String service = advertisement
                ? exchange.getRequestURI().getQuery().substring("service=".length())
                : path.substring(path.lastIndexOf('/') + 1);
            final String name = path.substring(1, path.length()
                - (advertisement ? "/info/refs" : "/" + service).length());

            InputStream in = exchange.getRequestBody();
            if ("gzip".equals(exchange.getRequestHeaders().getFirst("Content-Encoding"))) {
                in = new GZIPInputStream(in);
            }
            final ByteArrayOutputStream out = new ByteArrayOutputStream();

            try (Repository repository = new FileRepositoryBuilder()
                    .setGitDir(root.resolve(name).toFile()).setMustExist(true).build()) {
                serve(repository, service, advertisement, in, out);
            }

            exchange.getResponseHeaders().add("Content-Type",
                "application/x-" + service + (advertisement ? "-advertisement" : "-result"));
            exchange.sendResponseHeaders(200, out.size());
            out.writeTo(exchange.getResponseBody());
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void serve(final Repository repository, final String service,
                       final boolean advertisement, final InputStream in,
                       final OutputStream out) throws Exception {
        final PacketLineOut pckOut = new PacketLineOut(out);
        if (advertisement) {
            pckOut.writeString("# service=" + service + "\n");
            pckOut.end();
        }
        if ("git-upload-pack".equals(service)) {
            final UploadPack upload = new UploadPack(repository);
            upload.setBiDirectionalPipe(false);
            if (advertisement) {
                upload.sendAdvertisedRefs(new PacketLineOutRefAdvertiser(pckOut));
            } else {
                upload.upload(in, out, null);
            }
        } else {
            final ReceivePack receive = new ReceivePack(repository);
            receive.setBiDirectionalPipe(false);
            receive.setAllowNonFastForwards(true);
            if (advertisement) {
                receive.sendAdvertisedRefs(new PacketLineOutRefAdvertiser(pckOut));
            } else {
                receive.receive(in, out, null);
            }
        }
    }
}
