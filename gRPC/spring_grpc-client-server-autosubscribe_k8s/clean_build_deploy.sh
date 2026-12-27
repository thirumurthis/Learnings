#!/usr/bin/env bash

read -r -n 1 -p "Do you want to delete the deployed apps from default namespace? (y/n): " usrChoice
echo

DEPLOYMENT_MANIFEST_YAML="k8s_test_grpc.yaml"

if [[ "$usrChoice" =~ ^[Yy]$ && -f "$DEPLOYMENT_MANIFEST_YAML"  ]]; then
    kubectl delete -f "$DEPLOYMENT_MANIFEST_YAML"
else
    echo "Command canceled or the deployment manifest is not present in the path."
fi

read -r -n 1 -p "Do you want to build the app image? (y/n): " usrChoice1
echo

if [[ "$usrChoice1" =~ ^[Yy]$  ]]; then

    docker build --build-arg MODULE=server -t grpc-server:local .
    docker build --build-arg MODULE=client -t grpc-client:local .
else
    echo "Skipped the docker image build part"
fi

read -r -n 1 -p "Do you want to load the image to the kind cluster from local? (y/n): " usrChoice2
echo

if [[ "$usrChoice2" =~ ^[Yy]$  ]]; then

    kind load docker-image grpc-server:local --name dev-0
    kind load docker-image grpc-client:local --name dev-0
else
    echo "Skipped from loading image to the kind cluster."
fi

read -r -n 1 -p "Do you want to deploy the manifest from local to default namespace? (y/n): " usrChoice3
echo

if [[ "$usrChoice3" =~ ^[Yy]$  ]]; then

    kubectl apply -f k8s_test_grpc.yaml
else
   echo "Skipped deploying the manifest with apps to the default namespace."
fi

