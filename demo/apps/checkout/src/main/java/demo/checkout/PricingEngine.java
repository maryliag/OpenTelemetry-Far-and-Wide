package demo.checkout;

import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.api.trace.Span;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;

/** An optional legacy price source, with the current product store as fallback. */
public final class PricingEngine {
  private final OrderStore orders;

  PricingEngine(OrderStore orders) {
    this.orders = orders;
  }

  public int calculate() {
    // The agent opens this span via OTEL_INSTRUMENTATION_METHODS_INCLUDE; enrich it.
    Span span = Span.current();
    long started = System.nanoTime();
    String source = "store";
    String errorType = null;
    try {
      var endpoint = System.getenv("LEGACY_PRICING_URL");
      if (endpoint != null && !endpoint.isBlank()) {
        String failure;
        HttpURLConnection connection = null;
        try {
          connection = (HttpURLConnection) URI.create(endpoint).toURL().openConnection();
          connection.setConnectTimeout(2000);
          connection.setReadTimeout(2000);
          int status = connection.getResponseCode();
          if (status == 200) {
            // Set before parsing, so a 200 with an unparseable body is recorded as legacy.
            source = "legacy";
            try (var input = connection.getInputStream()) {
              return Integer.parseInt(new String(input.readAllBytes()).trim());
            }
          }
          failure = Integer.toString(status);
        } catch (IOException unavailable) {
          // An unavailable legacy source must not prevent a successful checkout.
          failure = unavailable.getClass().getName();
        } finally {
          if (connection != null) connection.disconnect();
        }
        // Fallback is handled, so the span stays OK; the event and counter make it visible.
        var fallback = Attributes.of(Telemetry.ERROR_TYPE, failure);
        span.addEvent("app.pricing.fallback", fallback);
        Telemetry.PRICING_FALLBACKS.add(1, fallback);
      }
      return orders.currentPrice();
    } catch (RuntimeException failed) {
      // Unhandled failure: the agent's method span records the exception; tag the duration too.
      errorType = failed.getClass().getName();
      throw failed;
    } finally {
      span.setAttribute(Telemetry.PRICING_SOURCE, source);
      var attributes =
          errorType == null
              ? Attributes.of(Telemetry.PRICING_SOURCE, source)
              : Attributes.of(Telemetry.PRICING_SOURCE, source, Telemetry.ERROR_TYPE, errorType);
      Telemetry.PRICING_DURATION.record(
          (System.nanoTime() - started) / 1_000_000_000.0, attributes);
    }
  }
}
