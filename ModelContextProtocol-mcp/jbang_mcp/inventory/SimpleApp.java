///usr/bin/env jbang "$0" "$@" ; exit $?
//JAVA 25

//DEPS org.springframework.boot:spring-boot-dependencies:4.2.0@pom
//DEPS org.springframework.ai:spring-ai-bom:2.1.0@pom
//DEPS org.springframework.boot:spring-boot-starter-web
//DEPS org.springframework.boot:spring-boot-starter-opentelemetry
//DEPS org.springframework.ai:spring-ai-starter-mcp-server-webmvc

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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import io.opentelemetry.api.trace.SpanContext;
import io.opentelemetry.api.trace.TraceFlags;
import io.opentelemetry.api.trace.TraceState;
import io.opentelemetry.context.Context;
import java.net.URI;

@SpringBootApplication
@RestController
public class SimpleApp {

    private final Tracer tracer;

    private final List<Item> inMemoryStore = Collections.synchronizedList(new ArrayList<>());

    public record ItemToBuy(String itemName, Integer purchaseQuantity, String comment, String traceId, String spanId) {}

    public record Item(String itemName, List<String> productTags, int availableQuantity, String description, double perUnitPrice,String traceId, String spanId) {
 
        // Deep-copy constructor
        public Item(Item other) {
            this(
                other.itemName(),
                other.productTags() != null ? new ArrayList<>(other.productTags()) : null,
                other.availableQuantity(),
                other.description(),
                other.perUnitPrice(),
                other.traceId(),
                other.spanId()
            );
        }

        // "Wither" method to return a new copy with one updated property
        public Item withAvailableQuantity(int newAvailableQuantity) {
            return new Item(
                this.itemName,
                this.productTags != null ? new ArrayList<>(this.productTags) : null,
                newAvailableQuantity,
                this.description,
                this.perUnitPrice,
                this.traceId,
                this.spanId
            );
        }
    }

    public SimpleApp(OpenTelemetry openTelemetry) {
        this.tracer = openTelemetry.getTracer("inventory.SimpleApp", "1.0.0");
    }

    public static void main(String[] args) {
        SpringApplication.run(SimpleApp.class, args);
    }

    @Bean
    CommandLineRunner loadInitialData() {
        return args -> {
            inMemoryStore.add(new Item("Apple Laptop",List.of("laptop"), 4, "Hand held Laptop Apple brand", 15.0,null,null));
            inMemoryStore.add(new Item("Logitech Keyboard", List.of("keyboard"),6, "Mechanical keyboard by logitect", 15.0,null,null));
            inMemoryStore.add(new Item("LG Monitor", List.of("monitor"), 15, "Monitor by LG", 10.0,null,null));
            inMemoryStore.add(new Item("Notebook",List.of("stationaries"), 20 ,"Student Notebook", 12.0,null,null));
            inMemoryStore.add(new Item("Pencil",List.of("stationares"), 5, "School Pencil", 8.0,null,null));
            inMemoryStore.add(new Item("Pen",List.of("stationaries"), 10, "Pen for the student", 9.0,null,null));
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


            itemSpan = tracer.spanBuilder("Items-Search-Child-Span")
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
                .filter(item -> (item.itemName().equalsIgnoreCase(name)))
                .findFirst()
                .orElseThrow(() -> new ItemNotFoundException("Item not found"));
    }

    @GetMapping("/item/{name}/quantity")
    public int getItemQuantity(@PathVariable String name) {
        Item item = getItem(name);
        return item.availableQuantity();
    }

    @PostMapping("/item")
    public ResponseEntity<Item> addItem(@RequestBody Item itemInfo){

        Item item = new Item(itemInfo.itemName(),itemInfo.productTags(),
                             itemInfo.availableQuantity(),itemInfo.description(), 
                             itemInfo.perUnitPrice(),itemInfo.traceId(),itemInfo.spanId());

        inMemoryStore.add(item);
        URI location = URI.create("/item/"+item.itemName());

        return ResponseEntity.created(location).body(item); 
    }

    @PostMapping ("/check-item")
    public ResponseEntity<Item> verifyItemAndUpdateQuantity(@RequestBody ItemToBuy itemInfo){

        String incomingTraceId = itemInfo.traceId();
        String incomingSpanId = itemInfo.spanId();

        Span itemSpan = null;

        if (!incomingTraceId.isEmpty() &&  !incomingTraceId.isBlank()
                && !incomingSpanId.isEmpty() && !incomingSpanId.isBlank()) {

            SpanContext parentSpanContext = SpanContext.createFromRemoteParent(
                        incomingTraceId, incomingSpanId, TraceFlags.getSampled(), TraceState.getDefault());
                
            Context context = Context.root().with(Span.wrap(parentSpanContext));


            itemSpan = tracer.spanBuilder("Order-Item-Child-Span")
            .setParent(context).startSpan();
        }else {

             itemSpan = tracer.spanBuilder("Order")
            .setAttribute("item.operation", "ORDER-ITEMS")
            .startSpan();
        }

        try (Scope scope = itemSpan.makeCurrent()) {
            itemSpan.addEvent("Order-Buy");

            Item getItemFromDB = getItem(itemInfo.itemName());
            Item exists = checkAvailbilityAndUpdateRemaining(getItemFromDB, itemInfo.purchaseQuantity());

            System.out.println("Updated Items "+exists);

            if (Objects.isNull(exists)){
                return ResponseEntity.notFound().build();
            }

            URI location = URI.create("/item/"+itemInfo.itemName());
                        itemSpan.setStatus(StatusCode.OK);
            return ResponseEntity.created(location).body(exists);
        } catch (Exception e) {
            itemSpan.recordException(e);
            itemSpan.setStatus(StatusCode.ERROR, "Item Search failed");
            throw new ItemNotFoundException("Error occurred while fetching items", e);
        } finally {
            itemSpan.end();
        }

        //    return ResponseEntity.internalServerError().build();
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

   public void updateInStoreMemory(Item newItem, String itemName){
    Iterator<Item> i = inMemoryStore.iterator();

    while(i.hasNext()) {
        Item e = i.next();
        if (e.itemName().equalsIgnoreCase(itemName)) {
            i.remove();
        }
     }

      Item addItem = new Item (newItem.itemName(), newItem.productTags(),
                               newItem.availableQuantity(), newItem.description(),
                               newItem.perUnitPrice(),newItem.traceId(),newItem.spanId());

      inMemoryStore.add(addItem);
   }

   public Item checkAvailbilityAndUpdateRemaining(Item checkItem, int purchaseQuantity){
          int existingQuantity = getItemQuantity(checkItem.itemName());

          System.out.println("Existing Item quantity [ "+existingQuantity +" ]; purchaseQunatity placed [ "+purchaseQuantity+" ]");

          if (purchaseQuantity > existingQuantity){
            return null;
          }

          int diffItem = existingQuantity - purchaseQuantity;
          
          Item clonedItem = new Item(checkItem);

          Item updatedInfo = clonedItem.withAvailableQuantity(diffItem);

          updateInStoreMemory(updatedInfo, updatedInfo.itemName());

          return updatedInfo;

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