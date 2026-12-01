package demo.checkout;

import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.context.Scope;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

/** Ordinary HTTP calls: telemetry and context propagation come from instrumentation. */
final class CommerceFlow {
  static String run() throws Exception {
    Span span = Telemetry.TRACER.spanBuilder("app.checkout.post_commit")
        .setSpanKind(SpanKind.INTERNAL).startSpan();
    try (Scope ignored = span.makeCurrent()) {
      return fanOut(span);
    } finally {
      span.end();
    }
  }

  private static String fanOut(Span span) throws Exception {
    var responses = new ArrayList<String>();
    for (String service : System.getenv().getOrDefault("COMMERCE_SERVICES", "").split(",")) {
      if (service.isBlank()) continue;
      var connection = (HttpURLConnection) URI.create("http://" + service + ":8080/work").toURL().openConnection();
      connection.setConnectTimeout(2000);
      connection.setReadTimeout(3000);
      try {
        if (connection.getResponseCode() != 200) {
          throw new IllegalStateException("Commerce service failed: " + service);
        }
        try (var input = connection.getInputStream()) {
          responses.add(new String(input.readAllBytes(), StandardCharsets.UTF_8).trim());
        }
      } catch (Exception error) {
        // Bounded: the configured commerce service name, never URLs or bodies.
        span.setAttribute(Telemetry.FAILED_BRANCH, service);
        span.recordException(error);
        span.setStatus(StatusCode.ERROR);
        throw error;
      } finally {
        connection.disconnect();
      }
    }
    return "[" + String.join(",", responses) + "]";
  }
}
