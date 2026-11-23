from dotenv import load_dotenv
from typing import Annotated, Literal

from langgraph.graph import StateGraph, START, END
from langgraph.graph.message import add_messages
#from langchain.chat_models import init_chat_model

from langchain_ollama import ChatOllama

from pydantic import BaseModel, Field

from typing_extensions import TypedDict

load_dotenv()  # Load environment variables from .env file

#llm = init_chat_model("ollama:qwen3.5:4b")  # Initialize the chat model
# to use local iollama
llm = ChatOllama(model="qwen3.5:4b", base_url="http://localhost:11434")  # Initialize the chat model

#Structure output parser segment 
# this will take a pydantic which is typing model in python
#  and convert it to a structured output parser which is used in langchain
# Basically asking LLM to basically match this pydatntic type
# the llm will know based on the input how to select the literal type based on input context

# we will use this in the LLM to read input and produce out put in this structured format
class MessageClassifier(BaseModel):
    # literal means exact value in here
    message_type: Literal["emotional","logical"] = Field(
        ..., 
        description="Classify if the message requires an emotional (therapist) or logical response."
        )

# below class used to control the flow of message
class State(TypedDict):
    # message property is of type list with the function add_messages
    # add_message is provided by the langgraph
    messages: Annotated[list, add_messages]  # List of messages in the state
    # for advanced graph we use below 
    message_type: str | None
    # below is optional to enable it will work fine
    next: str | None

def classify_message(state: State):
    # Use the LLM to classify the message type based on the last user message
    last_user_message = state["messages"][-1]
    classification = llm.with_structured_output(MessageClassifier)

    # tell the llm with the message 
    result = classification.invoke([
        {"role": "system", "content": """Classify the user message as either:
        - 'emotional': if it asks for emotional support, theraphy deals with feelings, or personal problems
        - 'logical': if it asks for facts, information, logical analysis, or practical solutions
        """},
        {"role":"user", "content": last_user_message.content}
        ])
    # this matches the state we defined.
    # when the graph is connected we can get value in next chain and use it
    return {"message_type": result.message_type}
    
    # Here we assume the LLM returns a string that is either "emotional" or "logical"
    #return {"messages": state["messages"], "message_type": result.message_type }

def router(state: State):

    #print(f"[router] input state {state}")

    message_type = state.get("message_type","logical")

    if message_type == "emotional":
        return {"next": "therapist"}

    return {"next": "logical"}

def therapist_agent(state: State):

    #print("[therapist_agent] flow")
    # Use the LLM to generate a response based on the last user message and the message type
    last_user_message = state["messages"][-1]
    messages = [
        {"role": "system", "content": "You are a compasinate therapist. Respond empathetically to the following message, ask thoughtful questions to help them explore feelings, avoid giving logical solutions unless explictly asked"},
          {"role": "user", "content": last_user_message.content} ]

    response = llm.invoke(messages)
    return {"messages": [{"role": "assistant", "content": response.content}]}


def logical_agent(state: State):
    #print(f"[logical_agent] flow")
    # Use the LLM to generate a response based on the last user message and the message type
    last_user_message = state["messages"][-1]
    messages = [
        {"role": "system", "content": "You are a logical assistant. Focus only on facts and information provide clear, concise answer on logic and evidence. Do not address emotions or provide emotional support. Be direct and straightforward in response "},
          {"role": "user", "content": last_user_message.content} ]

    response = llm.invoke(messages)
    return {"messages": [{"role": "assistant", "content": response.content}]}

# create graph builder, pass the class state
graph_builder = StateGraph(State)

graph_builder.add_node("classifier",classify_message)
graph_builder.add_node("router",router)
graph_builder.add_node("logical",logical_agent)
graph_builder.add_node("therapist",therapist_agent)

graph_builder.add_edge(START,"classifier")
graph_builder.add_edge("classifier", "router")

graph_builder.add_conditional_edges(
    "router",
    lambda state: state.get("next"),
    {"therapist":"therapist","logical":"logical"} #we are returing next dict
)

graph_builder.add_edge("therapist", END)
graph_builder.add_edge("logical",END)


graph = graph_builder.compile()

def run_chatbot ():
    state = {"messages": [], "message_type": None}

    while True:
        user_input= input("Input Message: ")
        if user_input == "exit" or user_input == "bye":
            print ("Bye!!!")
            break

        state["messages"] = state.get("messages", []) + [
            { "role": "user", "content": user_input}
        ]

        state = graph.invoke(state)

        if state.get("messages") and len(state.get("messages")) > 0 :
            last_message = state["messages"][-1]
            print(f"Assistant : {last_message.content}")

if __name__ == "__main__":
    run_chatbot()