# 1. Build the server and client Docker images locally
docker build --build-arg MODULE=server -t grpc-server:local .
docker build --build-arg MODULE=client -t grpc-client:local .

# create kind cluster with default configuration
kind create cluster --name dev-0 --config kind-config.yaml

# 2. Load the local images into your kind cluster (replace 'kind' with your cluster name if custom)
kind load docker-image grpc-server:local --name dev-0
kind load docker-image grpc-client:local --name dev-0

# testing deployment

# Deploy both pods and service
kubectl apply -f k8s_test_grpc.yaml

# Watch client logs to verify initial subscription
kubectl logs -f deployment/grpc-client

# In another terminal, restart the server pod to test automatic re-subscription
kubectl rollout restart deployment/grpc-server

# scale the grpc server to 0 to see the client logs trying subscribing to server
kubectl scale deployment/grpc-server --replicas 0