CLUSTER ?= far-wide-demo
LANGUAGES := go java dotnet python rails
IMAGES := far-wide-demo-gateway:local far-wide-demo-checkout:local far-wide-demo-inventory:local $(foreach language,$(LANGUAGES),far-wide-demo-$(language):local)

.PHONY: images load smoke alloy alloy-cloud

# Run from any directory: Make enters demo/ before invoking these recipes.
images:
	docker build --target gateway -t far-wide-demo-gateway:local -f proof/apps/Dockerfile proof/apps
	docker build -t far-wide-demo-checkout:local -f apps/checkout/Dockerfile .
	docker build --target inventory -t far-wide-demo-inventory:local -f proof/apps/Dockerfile proof/apps
	@set -e; for language in $(LANGUAGES); do \
		docker build -t "far-wide-demo-$$language:local" "apps/$$language"; \
	done

load:
	kind load docker-image --name $(CLUSTER) $(IMAGES)

# The gateway must already be port-forwarded to localhost:8080.
smoke:
	python3 scripts/check-flow.py

# OTLP gateway (tail sampling) in front of the local lgtm stack. Apply lgtm.yaml first.
alloy:
	kubectl create configmap alloy-config -n observability --from-file=config.alloy=observability/alloy/config-local.alloy --dry-run=client -o yaml | kubectl apply -f -
	kubectl apply -f observability/alloy.yaml
	kubectl rollout restart deployment/alloy -n observability
	kubectl rollout status deployment/alloy -n observability --timeout=120s

# Same, and also export to Grafana Cloud. Needs Secret grafana-cloud-otlp (see README).
alloy-cloud:
	kubectl get secret grafana-cloud-otlp -n observability >/dev/null
	kubectl create configmap alloy-config -n observability --from-file=config.alloy=observability/alloy/config-cloud.alloy --dry-run=client -o yaml | kubectl apply -f -
	kubectl apply -f observability/alloy.yaml
	kubectl rollout restart deployment/alloy -n observability
	kubectl rollout status deployment/alloy -n observability --timeout=120s
