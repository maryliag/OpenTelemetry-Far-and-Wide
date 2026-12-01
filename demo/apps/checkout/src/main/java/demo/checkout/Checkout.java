package demo.checkout;

import com.sun.net.httpserver.HttpServer;
import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.StatusCode;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;

public final class Checkout {
  public static void main(String[] args) throws Exception {
    var orders = new OrderStore();
    var executor = Executors.newFixedThreadPool(4);
    HttpServer server = HttpServer.create(new InetSocketAddress("0.0.0.0", 8080), 0);
    server.createContext("/checkout", exchange -> {
      HttpURLConnection connection = null;
      long start = System.nanoTime();
      String stage = "pricing";
      String outcome = "completed";
      String failedStage = "none";
      try {
        int price = new PricingEngine(orders).calculate();
        stage = "inventory";
        connection = (HttpURLConnection)
            URI.create("http://inventory:8080/inventory").toURL().openConnection();
        connection.setConnectTimeout(3000);
        connection.setReadTimeout(3000);
        int status = connection.getResponseCode();
        String inventory;
        try (var input = connection.getInputStream()) {
          inventory = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
        stage = "persist";
        long orderId = orders.createOrder(price);
        stage = "post_commit"; // the order is committed from here on
        String services = CommerceFlow.run();
        byte[] body = ("{\"price\":" + price + ",\"inventory\":" + inventory.trim()
            + ",\"orderId\":" + orderId + ",\"services\":" + services + "}\n").getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
      } catch (Exception error) {
        failedStage = stage;
        outcome = stage.equals("post_commit")
            ? "committed_downstream_failed" : "failed_before_commit";
        Span current = Span.current();
        current.recordException(error);
        current.setStatus(StatusCode.ERROR);
        System.err.println("event=checkout_failed outcome=" + outcome + " stage=" + stage
            + " error.type=" + error.getClass().getSimpleName());
        byte[] body = "checkout failed".getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(502, body.length);
        exchange.getResponseBody().write(body);
      } finally {
        Span.current().setAttribute(Telemetry.OUTCOME, outcome);
        Span.current().setAttribute(Telemetry.FAILED_STAGE, failedStage);
        Telemetry.ORDERS.add(1, Attributes.of(Telemetry.OUTCOME, outcome,
            Telemetry.FAILED_STAGE, failedStage));
        Telemetry.CHECKOUT_DURATION.record((System.nanoTime() - start) / 1e9,
            Attributes.of(Telemetry.OUTCOME, outcome));
        if (connection != null) {
          connection.disconnect();
        }
        exchange.close();
      }
    });
    server.setExecutor(executor);
    Runtime.getRuntime().addShutdownHook(new Thread(() -> {
      server.stop(5);
      executor.shutdown();
      orders.close();
    }));
    server.start();
    System.out.println("checkout listening on 8080; orders stored in PostgreSQL");
  }
}
