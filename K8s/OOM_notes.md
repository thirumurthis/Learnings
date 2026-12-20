To troubleshoot check below points as well


#### check the events on the pod

check the 
 kubectl get pod -o jsonpath='{.status.qosClass}' 

To inspect the  oom_score of a pod:

1. Run kubectl exec -it /bin/bash

2. To see the  oom_score, run cat/proc//oom_score

3. To see the  oom_score_adj, run cat/proc//oom_score_adj
