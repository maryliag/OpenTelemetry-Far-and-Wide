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
      Span span = Telemetry.TRACER.spanBuilder("app.checkout.process").startSpan();
      String outcome = "failed_before_commit";
      HttpURLConnection connection = null;
      try (var scope = span.makeCurrent()) {
        int price = new PricingEngine(orders).calculate();
        connection = (HttpURLConnection)
            URI.create("http://inventory:8080/inventory").toURL().openConnection();
        connection.setConnectTimeout(3000);
        connection.setReadTimeout(3000);
        int status = connection.getResponseCode();
        String inventory;
        try (var input = connection.getInputStream()) {
          inventory = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
        long orderId = orders.createOrder(price);
        // From here the order exists; a later failure is a partial completion.
        outcome = "committed_downstream_failed";
        String services = CommerceFlow.run();
        outcome = "committed";
        byte[] body = ("{\"price\":" + price + ",\"inventory\":" + inventory.trim()
            + ",\"orderId\":" + orderId + ",\"services\":" + services + "}\n").getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
      } catch (Exception error) {
        span.recordException(error);
        span.setStatus(StatusCode.ERROR, outcome);
        error.printStackTrace();
        byte[] body = error.toString().getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(502, body.length);
        exchange.getResponseBody().write(body);
      } finally {
        if (connection != null) {
          connection.disconnect();
        }
        exchange.close();
        var attributes = Attributes.of(Telemetry.CHECKOUT_OUTCOME, outcome);
        span.setAllAttributes(attributes);
        Telemetry.CHECKOUTS.add(1, attributes, io.opentelemetry.context.Context.current().with(span));
        span.end();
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
