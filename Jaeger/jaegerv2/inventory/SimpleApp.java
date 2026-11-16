///usr/bin/env jbang "$0" "$@" ; exit $?
//JAVA 25

//DEPS org.springframework.boot:spring-boot-dependencies:4.1.0@pom
//DEPS org.springframework.boot:spring-boot-starter-web
//DEPS org.springframework.boot:spring-boot-starter-opentelemetry

//FILES application.yaml

package inventory;

import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.context.Scope;

import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import io.opentelemetry.api.trace.SpanContext;
import io.opentelemetry.api.trace.TraceFlags;
import io.opentelemetry.api.trace.TraceState;
import io.opentelemetry.context.Context;

@SpringBootApplication
@RestController
public class SimpleApp {

    private final Tracer tracer;

    private final List<Item> inMemoryStore = Collections.synchronizedList(new ArrayList<>());

    public record Item(String itemName, int availableQuantity, String description, double perUnitPrice) {}


    public SimpleApp(OpenTelemetry openTelemetry) {
        this.tracer = openTelemetry.getTracer("inventory.SimpleApp", "1.0.0");
    }

    public static void main(String[] args) {
        SpringApplication.run(SimpleApp.class, args);
    }

    @Bean
    CommandLineRunner loadInitialData() {
        return args -> {
            inMemoryStore.add(new Item("Apple Laptop", 4, "Hand held Laptop Apple brand", 15.0));
            inMemoryStore.add(new Item("Logitect Mechanical Keyboard", 6, "Mechanical keyboard by logitect", 15.0));
            inMemoryStore.add(new Item("LG Monitor", 15, "Monitor by LG", 10.0));
            inMemoryStore.add(new Item("Notebook", 20, "Student Notebook", 12.0));
            inMemoryStore.add(new Item("Pencil", 5, "School Pencil", 8.0));
            inMemoryStore.add(new Item("Pen", 10, "Pen for the student", 9.0));
            System.out.println("Loaded " + inMemoryStore.size() + " items into memory.");
        };
    }

    @GetMapping("/items")
    public ResponseEntity<List<Item>> getItems(@RequestParam(required = false) Optional<String> traceId,
                                               @RequestParam(required = false) Optional<String> spanId) throws Exception{

        String incomingTraceId = traceId.orElse("");
        String incomingSpanId = spanId.orElse("");

        Span itemSpan = null;

        if (!incomingTraceId.isEmpty() &&  !incomingTraceId.isBlank()
                && !incomingSpanId.isEmpty() && !incomingSpanId.isBlank()) {

            SpanContext parentSpanContext = SpanContext.createFromRemoteParent(
                        incomingTraceId, incomingSpanId, TraceFlags.getSampled(), TraceState.getDefault());
                
            Context context = Context.root().with(Span.wrap(parentSpanContext));


            itemSpan = tracer.spanBuilder("Child-Span")
            .setParent(context).startSpan();
        }else {

             itemSpan = tracer.spanBuilder("Items-Search")
            .setAttribute("item.operation", "LIST-ITEMS")
            .startSpan();
        }

        
        try (Scope scope = itemSpan.makeCurrent()) {
            itemSpan.addEvent("List items");
            Thread.sleep(150);
 
            itemSpan.setStatus(StatusCode.OK);
        } catch (Exception e) {
            itemSpan.recordException(e);
            itemSpan.setStatus(StatusCode.ERROR, "Item Search failed");
            throw new ItemNotFoundException("Error occurred while fetching items", e);
        } finally {
            itemSpan.end();
        }
        return ResponseEntity.ok(inMemoryStore);
    }


    @GetMapping ("/item/{name}")
    public Item getItem(@PathVariable String name) {
        return inMemoryStore.stream()
                .filter(item -> (item.itemName().equalsIgnoreCase(name) || item.itemName().toLowerCase().contains(name.toLowerCase())))
                .findFirst()
                .orElseThrow(() -> new ItemNotFoundException("Item not found"));
    }

    @GetMapping("/item/{name}/quantity")
    public int getItemQuantity(@PathVariable String name) {
        Item item = getItem(name);
        return item.availableQuantity();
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

class ItemNotFoundException extends RuntimeException {
    public ItemNotFoundException(String message) {
        super(message);
    }

    public ItemNotFoundException(String message, Throwable cause) {
        super(message, cause);
    }
}