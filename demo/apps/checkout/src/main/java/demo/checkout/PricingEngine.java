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
    long start = System.nanoTime();
    // Source is "store" unless the legacy source returns a usable price.
    String source = "store";
    String errorType = null;
    try {
      var endpoint = System.getenv("LEGACY_PRICING_URL");
      if (endpoint != null && !endpoint.isBlank()) {
        HttpURLConnection connection = null;
        try {
          connection = (HttpURLConnection) URI.create(endpoint).toURL().openConnection();
          connection.setConnectTimeout(2000);
          connection.setReadTimeout(2000);
          if (connection.getResponseCode() == 200) {
            try (var input = connection.getInputStream()) {
              int price = Integer.parseInt(new String(input.readAllBytes()).trim());
              source = "legacy";
              return price;
            }
          }
          fallback("non_200");
        } catch (IOException unavailable) {
          // An unavailable legacy source must not prevent a successful checkout.
          fallback("unavailable");
        } catch (NumberFormatException unparseable) {
          fallback("unparseable");
        } finally {
          if (connection != null) connection.disconnect();
        }
      }
      return orders.currentPrice();
    } catch (RuntimeException | Error error) {
      errorType = error.getClass().getSimpleName();
      throw error;
    } finally {
      var attributes = Attributes.builder().put(Telemetry.PRICING_SOURCE, source);
      if (errorType != null) attributes.put(Telemetry.ERROR_TYPE, errorType);
      Span.current().setAttribute(Telemetry.PRICING_SOURCE, source);
      Telemetry.PRICING_DURATION.record((System.nanoTime() - start) / 1e9, attributes.build());
    }
  }

  private static void fallback(String reason) {
    var attributes = Attributes.of(Telemetry.FALLBACK_REASON, reason);
    Span.current().addEvent("pricing.fallback", attributes);
    Telemetry.PRICING_FALLBACK.add(1, attributes);
  }
}
