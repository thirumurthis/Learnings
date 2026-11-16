-- to install the kind cluster

kind create cluster --config kind-config.yaml --name dev0


-- to install the jaeger default in-memory

helm upgrade --install jaeger jaegertracing/jaeger


-- to install the service

kubectl -n jaeger apply -f jaeger-svc-np.yaml