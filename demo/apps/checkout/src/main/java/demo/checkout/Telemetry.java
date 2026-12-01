package demo.checkout;

import io.opentelemetry.api.GlobalOpenTelemetry;
import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.metrics.DoubleHistogram;
import io.opentelemetry.api.metrics.LongCounter;
import io.opentelemetry.api.metrics.Meter;
import io.opentelemetry.api.trace.Tracer;

/** Meter and tracer from the injected OpenTelemetry Java agent (no SDK in the app). */
final class Telemetry {
  static final String SCOPE = "far-wide.checkout";

  static final AttributeKey<String> OUTCOME = AttributeKey.stringKey("app.checkout.outcome");
  static final AttributeKey<String> FAILED_STAGE = AttributeKey.stringKey("app.checkout.failed_stage");
  static final AttributeKey<String> FAILED_BRANCH = AttributeKey.stringKey("app.checkout.failed_branch");
  static final AttributeKey<String> PRICING_SOURCE = AttributeKey.stringKey("app.pricing.source");
  static final AttributeKey<String> FALLBACK_REASON =
      AttributeKey.stringKey("app.pricing.fallback.reason");
  static final AttributeKey<String> ERROR_TYPE = AttributeKey.stringKey("error.type");

  static final Meter METER = GlobalOpenTelemetry.getMeter(SCOPE);
  static final Tracer TRACER = GlobalOpenTelemetry.getTracer(SCOPE);

  static final LongCounter ORDERS =
      METER.counterBuilder("app.checkout.orders").setUnit("{order}")
          .setDescription("Checkout requests by final outcome").build();
  static final DoubleHistogram CHECKOUT_DURATION =
      METER.histogramBuilder("app.checkout.duration").setUnit("s")
          .setDescription("Checkout request duration by outcome").build();
  static final LongCounter PRICING_FALLBACK =
      METER.counterBuilder("app.pricing.fallback").setUnit("{fallback}")
          .setDescription("Legacy pricing fallbacks to the product store").build();
  static final DoubleHistogram PRICING_DURATION =
      METER.histogramBuilder("app.pricing.duration").setUnit("s")
          .setDescription("Price calculation duration by source").build();

  private Telemetry() {}
}
