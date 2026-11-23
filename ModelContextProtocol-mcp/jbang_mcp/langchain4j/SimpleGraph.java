package langchain4j;

import org.springframework.beans.factory.annotation.Autowired;

import dev.langchain4j.memory.chat.ChatMemoryProvider;
import dev.langchain4j.memory.chat.TokenWindowChatMemory;
import dev.langchain4j.model.TokenCountEstimator;

///usr/bin/env jbang "$0" "$@" ; exit $?
//JAVA 25

//DEPS org.springframework.boot:spring-boot-dependencies:4.2.0@pom
//DEPS org.springframework.ai:spring-ai-bom:2.1.0@pom
//---//DEPS dev.langchain4j:langchain4j-community-bom:1.24.0@pom
//DEPS dev.langchain4j:langchain4j-open-ai-spring-boot4-starter:1.24.0-beta34
//DEPS dev.langchain4j:langchain4j-spring-boot4-starter:1.24.0-beta34
//---//DEPS dev.langchain4j:langchain4j-community-llm-graph-transformer:1.24.0
//----//DEPS org.bsc.langgraph4j:langgraph4j-core
//DEPS dev.langchain4j:langchain4j-open-ai:1.24.0
//DEPS dev.langchain4j:langchain4j:1.24.0

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.openai.OpenAiChatModel;
import dev.langchain4j.service.AiServices;
import dev.langchain4j.service.MemoryId;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;

import dev.langchain4j.service.spring.AiService;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

import dev.langchain4j.service.MemoryId;
import dev.langchain4j.service.Result;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.spring.AiService;

import static dev.langchain4j.service.spring.AiServiceWiringMode.EXPLICIT;

@SpringBootApplication
public class SimpleGraph {

        public static void main(String[] args) {
            var model = OpenAiChatModel.builder()
                    .baseUrl("http://localhost:11434/v1")
                    //.apiKey("ollama")
                    .modelName("qwen3.5:4b")
                    .build();
                    //.apiKey(System.getenv("OPENAI_API_KEY"))
                    //.modelName("gpt-4o-mini")
                    //.build();

                 Assistant bot = AiServices.builder(Assistant.class)
                .chatModel(model)
                .build();

                String query = "What is 5+12?";

                String response = bot.chat(query);

                System.out.println("Response: "+ response);
    }

//@AiService(wiringMode = EXPLICIT, chatModel = "ollamaChatModel")
@AiService 
interface Assistant {

     @SystemMessage("""
           you are an assistant to answer queries. please provide answers to the query
            """)
    //Result<String> answer(@MemoryId String memoryId, @UserMessage String userMessage);

    String chat(String userMessage);
  }
}
