#!/usr/bin/env bash

read -r -n 1 -p "Do you want to clean build and deploy apps from default namespace? (y/n): " usrChoice
echo # Adds a newline after the single-character input

DEPLOYMENT_MANIFEST_YAML="k8s_test_grpc.yaml"

if [[ "$usrChoice" =~ ^[Yy]$ && -f "$DEPLOYMENT_MANIFEST_YAML"  ]]; then
    kubectl delete -f "$DEPLOYMENT_MANIFEST_YAML"
    docker build --build-arg MODULE=server -t grpc-server:local .
    docker build --build-arg MODULE=client -t grpc-client:local .

    kind load docker-image grpc-server:local --name dev-0
    kind load docker-image grpc-client:local --name dev-0

    kubectl apply -f k8s_test_grpc.yaml
else
    echo "Command canceled or the deployment manifest is not present in the path."
fi

