package demo.checkout;

import io.opentelemetry.api.GlobalOpenTelemetry;
import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.metrics.DoubleHistogram;
import io.opentelemetry.api.metrics.LongCounter;
import io.opentelemetry.api.trace.Tracer;

/** Business instruments, created once. The Java agent supplies the SDK and exporters. */
final class Telemetry {
  static final String SCOPE = "demo.checkout";

  static final AttributeKey<String> PRICING_SOURCE = AttributeKey.stringKey("app.pricing.source");
  static final AttributeKey<String> CHECKOUT_OUTCOME = AttributeKey.stringKey("app.checkout.outcome");
  static final AttributeKey<String> ERROR_TYPE = AttributeKey.stringKey("error.type");

  static final Tracer TRACER = GlobalOpenTelemetry.getTracer(SCOPE);

  static final LongCounter PRICING_FALLBACKS = GlobalOpenTelemetry.getMeter(SCOPE)
      .counterBuilder("app.pricing.fallback")
      .setUnit("{fallback}")
      .setDescription("Checkouts priced from the product store because the legacy source failed")
      .build();

  static final DoubleHistogram PRICING_DURATION = GlobalOpenTelemetry.getMeter(SCOPE)
      .histogramBuilder("app.pricing.duration")
      .setUnit("s")
      .setDescription("Time to price one checkout, including any legacy attempt")
      .build();

  static final LongCounter CHECKOUTS = GlobalOpenTelemetry.getMeter(SCOPE)
      .counterBuilder("app.checkout.completed")
      .setUnit("{order}")
      .setDescription("Checkout attempts by whether the order was committed")
      .build();

  private Telemetry() {}
}
