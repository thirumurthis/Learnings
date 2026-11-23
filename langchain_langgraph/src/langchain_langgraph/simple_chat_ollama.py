from dotenv import load_dotenv
from typing import Annotated, Literal

from langgraph.graph import StateGraph, START, END
from langgraph.graph.message import add_messages
#from langchain.chat_models import init_chat_model

from langchain_ollama import ChatOllama

from pydantic import BaseModel, Field

from typing_extensions import TypedDict

load_dotenv()  # Load environment variables from .env file

'''
This code simply generates a graph 

   START -> chatbot -> END

'''

#llm = init_chat_model("ollama:qwen3.5:4b")  # Initialize the chat model
# to use local iollama
llm = ChatOllama(model="qwen3.5:4b", base_url="http://localhost:11434")  # Initialize the chat model

# below class used to control the flow of message
class State(TypedDict):
    # message property is of type list with the function add_messages
    # add_message is provided by the langgraph
    message: Annotated[list, add_messages]  # List of messages in the state


# create graph builder, pass the class state
graph_builder = StateGraph(State)

def chatbot(state: State):
    #return {"message": [llm.chat(state["message"])]}  # use this for other model provider like claude, etc
    return {"message": [llm.invoke(state["message"])]}  # use this for ollama model provider

graph_builder.add_node("chatbot", chatbot)
graph_builder.add_edge(START, "chatbot")
graph_builder.add_edge("chatbot", END)

graph = graph_builder.compile()

user_input = input("Enter a message: ")

state = graph.invoke({"message": [{"role": "user", "content": user_input}]})


print (state["message"][-1].content)