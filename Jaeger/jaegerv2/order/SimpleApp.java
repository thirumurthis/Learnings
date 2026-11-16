///usr/bin/env jbang "$0" "$@" ; exit $?
//JAVA 25

//DEPS org.springframework.boot:spring-boot-dependencies:4.1.0@pom
//DEPS org.springframework.boot:spring-boot-starter-web
//DEPS org.springframework.boot:spring-boot-starter-opentelemetry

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
import java.util.ArrayList;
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

    public static String baseInvertoryUrl = "http://localhost:8081";
    //public static String inventoryServiceUrl = baseInvertoryUrl + "/items?traceId=%s&spanId=%s";

    public SimpleApp(OpenTelemetry openTelemetry, RestClient restClient) {
        this.tracer = openTelemetry.getTracer("order.SimpleApp", "1.0.0");
        this.restClient = restClient;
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
    public Order createOrder(@RequestBody OrderInput orderInput) throws InterruptedException {
        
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

            // check if the item is available in inventory
            Item itemAvailable = getItem(orderInput.itemName(), traceId, spanId);
            System.out.println("input" + orderInput.toString());
            System.out.println("Item available in inventory: " + orderInput.itemName() + ", Quantity: " + itemAvailable.availableQuantity());
            if (itemAvailable.availableQuantity() <= orderInput.quantity()) {
                throw new ItemNotAvailableException("Requested quantity is not available in inventory");
            }

            String id = String.valueOf(orderCounter.incrementAndGet());

            OrderInput orderInputWithItemDetails = 
               new OrderInput(itemAvailable.itemName(), orderInput.quantity(), itemAvailable.description());

            order = new Order(id, new Date(), orderInputWithItemDetails);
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
    public List<Item> getItems(@RequestParam(required = false) Optional<String> traceId,
                               @RequestParam(required = false) Optional<String> spanId){

        String incomingTraceId = traceId.orElse("");
        String incomingSpanId = spanId.orElse("");

        Span itemSpan;

        if(!incomingTraceId.isEmpty() &&  !incomingTraceId.isBlank()
                && !incomingSpanId.isEmpty() && !incomingSpanId.isBlank()) {

            SpanContext parentSpanContext = SpanContext.createFromRemoteParent(
                        incomingTraceId, incomingSpanId, TraceFlags.getSampled(), TraceState.getDefault());
                
            Context context = Context.root().with(Span.wrap(parentSpanContext));

            itemSpan = tracer.spanBuilder("Child-Span")
            .setParent(context).startSpan();
        } else {
            itemSpan =  tracer.spanBuilder("App-A-Items-Search")
            .setAttribute("item.operation", "LIST-ITEMS")
            .startSpan();
        }

        try(Scope scope = itemSpan.makeCurrent()) {

            SpanContext context = itemSpan.getSpanContext();
            System.out.println("TraceId: " + context.getTraceId());
            System.out.println("SpanId: " + context.getSpanId());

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

    public Item getItem(String itemName, String traceId, String spanId) {

       List<Item> items = getItems(Optional.ofNullable(traceId), Optional.ofNullable(spanId));

        Item item = items.stream()
                .filter(vItem -> (vItem.itemName().equalsIgnoreCase(itemName) || vItem.itemName().toLowerCase().contains(itemName.toLowerCase())))
                .findFirst()
                .orElseThrow(() -> new ItemNotFoundException("Item not found"));  
        
                return item;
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

record Item(String itemName, Integer availableQuantity, String description, double perUnitPrice) {}
record OrderInput(String itemName, Integer quantity, String description) {
    @JsonCreator
    public static OrderInput create(
            @JsonProperty("itemName") String itemName,
            @JsonProperty("quantity") String quantityStr,
            @JsonProperty("description") String description) {
        
        Integer parsedQty = (quantityStr == null || quantityStr.isBlank())? 0 : Integer.parseInt(quantityStr.trim());
        
        return new OrderInput(itemName, parsedQty, description);
    }
}
record Order(String orderId, @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd HH:mm:ss", timezone = "UTC") Date orderDate, OrderInput orderInput) {}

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