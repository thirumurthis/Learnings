///usr/bin/env jbang "$0" "$@" ; exit $?
//JAVA 25

//DEPS org.springframework.boot:spring-boot-dependencies:4.1.0@pom
//DEPS org.springframework.ai:spring-ai-bom:2.0.0@pom
//DEPS org.springframework.boot:spring-boot-starter-web
//DEPS org.springframework.boot:spring-boot-starter-opentelemetry
//DEPS org.springframework.ai:spring-ai-starter-mcp-server-webmvc


//FILES application.yaml

package order;

import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.api.trace.TraceFlags;
import io.opentelemetry.api.trace.TraceState;
import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.context.Scope;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;

import java.beans.BeanProperty;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.Date;
import io.opentelemetry.api.trace.SpanContext;
import org.springframework.web.client.RestClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.MediaType;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonFormat;

import java.util.Optional;
import io.opentelemetry.context.Context;

@SpringBootApplication
@RestController
public class SimpleApp {

    private final Tracer tracer;

    private final RestClient restClient;

    private final List<Order> inMemoryStore = Collections.synchronizedList(new ArrayList<>());

    public static String baseInvertoryUrl = "http://localhost:8081";
    //public static String inventoryServiceUrl = baseInvertoryUrl + "/items?traceId=%s&spanId=%s";

    public SimpleApp(OpenTelemetry openTelemetry, RestClient restClient) {
        this.tracer = openTelemetry.getTracer("order.SimpleApp", "1.0.0");
        this.restClient = restClient;
    }

    @Bean
    public static ToolCallbackProvider orderToolCallbackProvider(SimpleApp simpleApp) {
        ToolCallbackProvider provider = MethodToolCallbackProvider.builder()
                .toolObjects(simpleApp)
                .build();
        System.out.println(">>> Registered MCP tools: " + provider.getToolCallbacks().length);
        return provider;
    }
    @Bean
    public static RestClient restClientBuilder() {
        return RestClient.builder()
        .baseUrl(baseInvertoryUrl)
        .build();
    }

    List<Order> orders = new ArrayList<>();
    AtomicInteger orderCounter = new AtomicInteger(0);

    public static void main(String[] args) {
        SpringApplication.run(SimpleApp.class, args);
    }

    @PostMapping("/order")
    /* 
    @Tool(name="create_order",
          description = """
            Places the order for the order input object
            The OrderInput object fields are 
                itemName => data type: String, description: name of the item
                quantity => data type: Integer, description: quantity or number item for the input order to be placed
                comment => data type: String , description: comment for the item added by the user or provided part of input can be null or empty
                itemDescription => data type: String , description: description of the item can be null or empty.
    """)
    */
    public Order createOrder(@RequestBody OrderInput orderInput) throws InterruptedException {

        return createOrderWithInputData(orderInput);
    }

    @Tool(name = "createOrder", 
    description = """
       Places a new order for an item with a given quantity.
       Places the order for the order input object
       The OrderInput object fields are 
            itemName => data type: String, description: name of the item
            quantity => data type: Integer, description: quantity or number item for the input order to be placed
            comment => data type: String , description: comment for the item added by the user or provided part of input can be null or empty
            itemDescription => data type: String , description: description of the item can be null or empty.
    """)
    public Order createOrderTool(
            @ToolParam(description = "Name of the item to order, e.g. 'pen'") String itemName,
            @ToolParam(description = "Quantity or number of items to order") Integer quantity,
            @ToolParam(required = false, description = "Optional comment for the order") String comment,
            @ToolParam(required = false, description = "Optional description of the item") String itemDescription
    ) throws InterruptedException {
        OrderInput input = new OrderInput(
                itemName,
                quantity != null ? quantity : 1,
                comment != null ? comment : "",
                itemDescription != null ? itemDescription : ""
        );
        return createOrderWithInputData(input);
    }

    private Order createOrderWithInputData(@jakarta.annotation.Nonnull OrderInput orderInput) throws InterruptedException {
        if (Objects.requireNonNull(orderInput).itemName().isEmpty()) {
            throw new IllegalArgumentException("Item name cannot be empty");
        }

        Order order;
        Span orderSpan = tracer.spanBuilder("order-creation")
            .setAttribute("order.itemName", orderInput.itemName())
            .setAttribute("order.operation", "CREATED")
            //.setAllAttributes(null)
            .startSpan();

        try (Scope scope = orderSpan.makeCurrent()) {

            String traceId = orderSpan.getSpanContext().getTraceId();
            String spanId = orderSpan.getSpanContext().getSpanId();

            ItemToBuy itemToBuy = new ItemToBuy(orderInput.itemName(), orderInput.quantity(), orderInput.comment(),traceId,spanId);

            Item orderResponse = restClient.post()
                .uri(uriBuilder -> uriBuilder
                    .path("/check-item")
                    .build())
                .contentType(MediaType.APPLICATION_JSON)
                .body(itemToBuy)
                .retrieve()
                .body(new ParameterizedTypeReference<Item>() {});

            if (Objects.isNull(orderResponse)) {
                throw new ItemNotAvailableException(String.format("Order with the item {%s} is not placed", orderInput.itemName()));
            }

            String id = String.valueOf(orderCounter.incrementAndGet());

            OrderInput orderInputWithItemDetails =
               new OrderInput(orderResponse.itemName(), orderInput.quantity(), orderInput.comment(),orderResponse.description());

            order = new Order(id, new Date(), orderInputWithItemDetails,"CREATED");
            Span.current().setAttribute("order.id", id);

            orderSpan.addEvent("Create order");

            Thread.sleep(150);
            orders.add(order);

            orderSpan.setStatus(StatusCode.OK);

        } catch (Exception e) {
            orderSpan.recordException(e);
            orderSpan.setStatus(StatusCode.ERROR, "Order Create failed");
            e.printStackTrace();
            throw e;
        } finally {
            orderSpan.end();
        }

        return order;
    }

    @GetMapping ("/items")
    public List<Item> getItems(){

        Span itemSpan =  tracer.spanBuilder("Order-Item-Search")
            .setAttribute("order.operation", "LIST-ITEMS")
            .startSpan();

        try(Scope scope = itemSpan.makeCurrent()) {

            SpanContext context = itemSpan.getSpanContext();
            //System.out.println("TraceId: " + context.getTraceId());
            //System.out.println("SpanId: " + context.getSpanId());

            String parentItemTraceId = context.getTraceId();
            String parentItemSpanId = context.getSpanId();

            return restClient.get()
                .uri(uriBuilder -> uriBuilder
                    .path("/items")
                    .queryParam("traceId", parentItemTraceId)
                    .queryParam("spanId", parentItemSpanId)
                    .build())
                .retrieve()
                .body(new ParameterizedTypeReference<List<Item>>() {});

        } finally {
            itemSpan.end();
        }
    }


    @ExceptionHandler({ItemNotFoundException.class, Exception.class})
    public ResponseEntity<Map<String, String>> handleServerError(Exception ex) {
       Map<String, String> errorResponse = Map.of(
        "status", "500",
        "error", "Internal Server Error",
        "message", ex.getMessage()
      );
       return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(errorResponse);
    }

}

record ItemToBuy(String itemName, Integer purchaseQuantity, String comment, String traceId, String spanId) {}
record Item(String itemName, List<String> productTags, int availableQuantity, String description, double perUnitPrice,String traceId, String spanId) {}

record OrderInput(String itemName, Integer quantity, String comment, String itemDescription) {
    @JsonCreator
    public static OrderInput create(
            @JsonProperty("itemName") String itemName,
            @JsonProperty("quantity") String quantityStr,
            @JsonProperty("comment") String comment,
            @JsonProperty ("description") String itemDescription) {
        
        Integer parsedQty = (quantityStr == null || quantityStr.isBlank())? 
                   0 : Integer.parseInt(quantityStr.trim());
        
        return new OrderInput(itemName, parsedQty, comment,itemDescription);
    }
}
record Order(String orderId, 
             @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd HH:mm:ss", timezone = "UTC") Date orderDate, 
             OrderInput orderInput,
             String status) {}

class ItemNotFoundException extends RuntimeException {
    public ItemNotFoundException(String message) {
        super(message);
    }

    public ItemNotFoundException(String message, Throwable cause) {
        super(message, cause);
    }
}

class ItemNotAvailableException extends RuntimeException {
    public ItemNotAvailableException(String message) {
        super(message);
    }

    public ItemNotAvailableException(String message, Throwable cause) {
        super(message, cause);
    }
}