package langchain4j;

///usr/bin/env jbang "$0" "$@" ; exit $?
//JAVA 25

//DEPS org.springframework.boot:spring-boot-dependencies:4.2.0@pom
//DEPS org.springframework.ai:spring-ai-bom:2.1.0@pom
//DEPS org.bsc.langgraph4j:langgraph4j-bom:1.9.10@pom
//---//DEPS dev.langchain4j:langchain4j-community-bom:1.24.0-beta34@pom
//----//DEPS dev.langchain4j:langchain4j-bom:1.24.0-beta34@pom
//DEPS org.bsc.langgraph4j:langgraph4j-core
//DEPS dev.langchain4j:langchain4j-open-ai:1.24.1
//DEPS dev.langchain4j:langchain4j:1.24.1
//DEPS dev.langchain4j:langchain4j-mcp:1.24.0-beta34
//DEPS org.slf4j:slf4j-api:2.0.17
//DEPS org.slf4j:slf4j-simple:2.0.17

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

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
import org.bsc.langgraph4j.state.AgentState;
// // import dev.langchain4j.data.message.UserMessage;

import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.openai.OpenAiChatModel;
import dev.langchain4j.service.AiServices;
import dev.langchain4j.service.MemoryId;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;

import dev.langchain4j.mcp.McpToolProvider;
import dev.langchain4j.mcp.client.DefaultMcpClient;
import dev.langchain4j.mcp.client.McpClient;
import dev.langchain4j.mcp.client.transport.McpTransport;
import dev.langchain4j.mcp.client.transport.stdio.StdioMcpTransport;
import dev.langchain4j.service.tool.ToolErrorHandlerResult;

import dev.langchain4j.service.AiServices;

import static org.bsc.langgraph4j.StateGraph.START;
import static org.bsc.langgraph4j.GraphDefinition.END;
import static org.bsc.langgraph4j.GraphDefinition.START;
import static org.bsc.langgraph4j.StateGraph.END;
import static org.bsc.langgraph4j.action.AsyncNodeAction.node_async;

public class Graph3MCP {

    public static void main(String[] args) throws GraphStateException {

        ExecutorService daemonExecutor = Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r);
            t.setDaemon(true);
            return t;
        });

        McpTransport transport = new StdioMcpTransport.Builder()
        .command(List.of(
                "java",
                "-Dspring.ai.mcp.server.stdio=true",
                "-jar",
                "C:\\thiru\\edu\\AI-mcp\\jar\\mcp-server-0.0.1-SNAPSHOT.jar"
        ))
        .logEvents(false) // Set to true only for debugging MCP JSON-RPC traffic
        .build();

        McpClient mcpClient = new DefaultMcpClient.Builder()
        .transport(transport)
        .build();

        McpToolProvider toolProvider = McpToolProvider.builder()
        .mcpClients(mcpClient)
        .build();

        double startTime = System.currentTimeMillis();
        var model = OpenAiChatModel.builder()
                .baseUrl("http://localhost:11434/v1")
                // .apiKey("ollama")
                .modelName("qwen3.5:4b")
                .build();

        var chatbotNode2 = node_async(state -> {
            String userMessage = state.<String>value("input").orElse("");
            String aiResponse = model.chat(userMessage);
            return Map.of("output", aiResponse);
        });

        //Assistant assistant = AiServices.builder(Assistant.class)
        //.chatModel(model)
        //.toolProvider(toolProvider)
        //.build();

        Assistant assistant = AiServices.builder(Assistant.class)
        .chatModel(model)
        .toolProvider(toolProvider)
        // Return argument parsing errors to the LLM so it can self-correct and retry
        .toolArgumentsErrorHandler((error, context) ->
                ToolErrorHandlerResult.text("Invalid tool arguments: " + error.getMessage()))
        // Return tool execution errors to the LLM (matches default behavior)
        .toolExecutionErrorHandler((error, context) ->
                ToolErrorHandlerResult.text("Tool execution failed: " + error.getMessage()))
        .build();

        // Your LangGraph4j node
        var chatbotNode = node_async(state -> {
            String userMessage = state.<String>value("input").orElse("");
            String aiResponse = assistant.chat(userMessage);
            return Map.of("output", aiResponse);
        });

        // Define the graph structure
        // var stateGraph = new StateGraph<>(SimpleState.SCHEMA, initData -> new
        // SimpleState(initData))
        StateGraph<AgentState> stateGraph = new StateGraph<>(AgentState::new)
                .addNode("chat", chatbotNode)
                // .addNode("responder", node_async(responderNode))
                // Define edges
                .addEdge(START, "chat") // Start with the greeter node
                // .addEdge("greeter", "responder")
                .addEdge("chat", END) // End after the responder node
        ;
        // Compile the graph
        var compiledGraph = stateGraph.compile();

        boolean printGraph = false;
        if (printGraph) {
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
                    false);
            System.out.println(plantUmlGraph.content());
        }

        var inputs = GraphInput.args(Map.of("input", "what arex the items from available in-memory list?"));

        var config = RunnableConfig.builder()
                .threadId("thread-1")
                .emitterExecutor(daemonExecutor)
                .build();

        // Run the graph

        compiledGraph.stream(inputs, config) // start streaming outputs from the graph execution
            .forEachAsync(output -> System.out.println("Step executed: " + output)) // process each output as it is produced
            .thenApply(GraphResult::from) // holds final result in GraphResult
            .exceptionally(ex -> { ex.printStackTrace(); return null; })
            .thenAccept(result -> { // process the final result
                //System.out.println("test result print: "+ result);
                //System.out.println("is result.isStateData()? "+result.isStateData());
                if (result.isStateData()) {
                    Map<String, Object> finalState = result.asStateData();
                    String botResponse = (String) finalState.getOrDefault("output", "No response");
                    System.out.println("Bot response: " + botResponse);
                } else if (result.isInterruptionMetadata()) {
                    System.out.println("Graph interrupted: " + result.asInterruptionMetadata());
                }
            }).join();

            double end1Time = System.currentTimeMillis();
            double diff1Seconds = (end1Time - startTime) / 1000.0;
            System.out.println("** completed ** - in  ( "+diff1Seconds+" ) seconds");
    }
}

// Define the state for our graph
class SimpleState extends AgentState {
    public static final String MESSAGES_KEY = "messages";

    // Define the schema for the state.
    // MESSAGES_KEY will hold a list of strings, and new messages will be appended.
    public static final Map<String, Channel<?>> SCHEMA = Map.of(
            MESSAGES_KEY, Channels.appender(ArrayList::new));

    public SimpleState(Map<String, Object> initData) {
        super(initData);
    }

    public List<String> messages() {
        return this.<List<String>>value("messages")
                .orElse(List.of());
    }
}

interface Assistant {
    String chat(String userMessage);
}
