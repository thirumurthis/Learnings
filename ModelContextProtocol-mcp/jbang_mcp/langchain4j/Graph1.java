package langchain4j;

///usr/bin/env jbang "$0" "$@" ; exit $?
//JAVA 25

//DEPS org.springframework.boot:spring-boot-dependencies:4.2.0@pom
//DEPS org.springframework.ai:spring-ai-bom:2.1.0@pom
//DEPS org.bsc.langgraph4j:langgraph4j-bom:1.9.10@pom
//DEPS org.bsc.langgraph4j:langgraph4j-core

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.bsc.langgraph4j.GraphStateException;
import org.bsc.langgraph4j.RunnableConfig;
import org.bsc.langgraph4j.GraphInput;
import org.bsc.langgraph4j.GraphRepresentation;
import org.bsc.langgraph4j.GraphResult;
import org.bsc.langgraph4j.StateGraph;
import org.bsc.langgraph4j.action.NodeAction;
import org.bsc.langgraph4j.state.AgentState;
import org.bsc.langgraph4j.state.Channels;
import org.bsc.langgraph4j.state.Channel;
import org.bsc.langgraph4j.CompiledGraph;

import static org.bsc.langgraph4j.StateGraph.START;
import static org.bsc.langgraph4j.GraphDefinition.END;
import static org.bsc.langgraph4j.GraphDefinition.START;
import static org.bsc.langgraph4j.StateGraph.END;
import static org.bsc.langgraph4j.action.AsyncNodeAction.node_async;

public class Graph1 {
    
      public static void main(String[] args) throws GraphStateException {
        // Initialize nodes
        GreeterNode greeterNode = new GreeterNode();
        ResponderNode responderNode = new ResponderNode();

        

        // Define the graph structure
       var stateGraph = new StateGraph<>(SimpleState.SCHEMA, initData -> new SimpleState(initData))
            .addNode("greeter", node_async(greeterNode))
            .addNode("responder", node_async(responderNode))
            // Define edges
            .addEdge(START, "greeter") // Start with the greeter node
            .addEdge("greeter", "responder")
            .addEdge("responder", END)   // End after the responder node
             ;
        // Compile the graph
        var compiledGraph = stateGraph.compile();

        // Option A: Generate Mermaid diagram syntax
        GraphRepresentation mermaidGraph = compiledGraph.getGraph(
            GraphRepresentation.Type.MERMAID, 
            "My Agent Workflow", 
            false // set to true to print conditional edge details
        );
        System.out.println(mermaidGraph.content());

        // Option B: Generate PlantUML diagram syntax
        GraphRepresentation plantUmlGraph = compiledGraph.getGraph(
            GraphRepresentation.Type.PLANTUML, 
            "My Agent Workflow", 
            false
        );
        System.out.println(plantUmlGraph.content());

        var inputs = GraphInput.args(Map.of("message","check what it is the model info?",
            "userId","demo-1")
        );

        var config = RunnableConfig.builder()
                        .threadId("thread-1")
                        .build();

        // Run the graph

        compiledGraph.stream(inputs, config) // start streaming outputs from the graph execution
                .forEachAsync( output -> // process each output as it is produced
                    System.out.println("Step executed: " + output))
                .thenApply( GraphResult::from ) // holds final result in GraphResult
                .thenAccept( result -> { // process the final result
                    if (result.isStateData()) {
                        System.out.println("Final state: " + result.asStateData());
                    } else if (result.isInterruptionMetadata()) {
                        System.out.println("Graph interrupted: " + result.asInterruptionMetadata());
                    }
                });

    }
}

// Define the state for our graph
class SimpleState extends AgentState {
    public static final String MESSAGES_KEY = "messages";

    // Define the schema for the state.
    // MESSAGES_KEY will hold a list of strings, and new messages will be appended.
    public static final Map<String, Channel<?>> SCHEMA = Map.of(
            MESSAGES_KEY, Channels.appender(ArrayList::new)
    );

    public SimpleState(Map<String, Object> initData) {
        super(initData);
    }

    public List<String> messages() {
        return this.<List<String>>value("messages")
                .orElse( List.of() );
    }
}

class ChatBot implements NodeAction<SimpleState> {
    @Override 
    public Map<String, Object> apply (SimpleState state){
        System.out.println("Chatbot execution.. current message: "+ state.message());
        return Map.of(SimpleState.MESSAGES_KEY, "What is the model being used? Are you ready assist");
    }
}

// Node that adds a greeting
class GreeterNode implements NodeAction<SimpleState> {
    @Override
    public Map<String, Object> apply(SimpleState state) {
        System.out.println("GreeterNode executing. Current messages: " + state.messages());
        return Map.of(SimpleState.MESSAGES_KEY, "Hello from GreeterNode!");
    }
}

// Node that adds a response
class ResponderNode implements NodeAction<SimpleState> {
    @Override
    public Map<String, Object> apply(SimpleState state) {
        System.out.println("ResponderNode executing. Current messages: " + state.messages());
        List<String> currentMessages = state.messages();
        if (currentMessages.contains("Hello from GreeterNode!")) {
            return Map.of(SimpleState.MESSAGES_KEY, "Acknowledged greeting!");
        }
        return Map.of(SimpleState.MESSAGES_KEY, "No greeting found.");
    }
}