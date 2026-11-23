from dotenv import load_dotenv

from typing import Annotated, Literal
from typing_extensions import TypedDict

from langgraph.graph import StateGraph, START, END
from langgraph.graph.message import add_messages
from langgraph.prebuilt import ToolNode, tools_condition

from langchain_ollama import ChatOllama
from langchain_core.tools import tool

# memory for the previous chat conversation
from langgraph.checkpoint.memory import MemorySaver

# human in the loop using interrupt 
from langgraph.types import interrupt, Command

load_dotenv()  # Load environment variables from .env file

memory = MemorySaver()

#llm = init_chat_model("ollama:qwen3.5:4b")  # Initialize the chat model
# to use local iollama
llm = ChatOllama(model="qwen3.5:4b", base_url="http://localhost:11434")  # Initialize the chat model

# below class used to control the flow of message
class State(TypedDict):
    # message property is of type list with the function add_messages
    # add_message is provided by the langgraph which will add the messages it uses
    messages: Annotated[list, add_messages]  # List of messages in the state


@tool
def get_stock_price(symbol: str) -> float:
    ''' Return the current price of the stock for the given symbol
    :param symbol: stock tiker symbol
    :return: current price of the stock
    '''
    return{
        "MSFT": {"company":"Microsoft", "price": "459.00"},
        "INTL": {"company":"Intel", "price": "52.00"},
        "APPL": {"company":"Apple", "price": "342.00"},
        "IBM": {"company": "IBM Corp", "price": "259.00"},
        "VOO": {"company": "Vanguard S&P 500 ETF", "price": "650.00" }
    }.get(symbol,0.0)

@tool
def buy_stock(symbol: str, quantity: int, total_price: float):
    '''Buying stocks for given the symbol and quantity'''
    decision = interrupt(f"Approve buying {quantity} quantity of {symbol} shares for {total_price:.2f}?")

    if decision == "yes" or decision == "YES":
        return f"order placed for {quantity} of stock share of symbol {symbol} for total price of {total_price}"
    else:
        return f"declined placing order of {symbol} for {quantity} quantity"


tools = [get_stock_price, buy_stock]

llm_with_tools= llm.bind_tools(tools)

def chatbot(state: State):
    # we use the configured tools to access
    return {"messages": [llm_with_tools.invoke(state["messages"])]}  # use this for ollama model provider


# create graph builder, pass the class state
graph_builder = StateGraph(State)

graph_builder.add_node("chatbot", chatbot)
graph_builder.add_node("tools", ToolNode(tools))

graph_builder.add_edge(START, "chatbot")
graph_builder.add_conditional_edges("chatbot",tools_condition) # this built method returns end
graph_builder.add_edge("tools","chatbot")
#below is not needed since the end is provided in tools
graph_builder.add_edge("chatbot", END)

graph = graph_builder.compile(checkpointer=memory)

def run_chatbot ():

    config = {'configurable':  {'thread_id': '1'}}
    state = {"messages": [], "message_type": None}

    user_input="what is the current price of VOO stock?"

    state = graph.invoke(
             {"messages":[{ "role": "user", "content": user_input}]},
             config=config)
    print(state["messages"][-1].content)

    user_input = "place an order for 12 number of MSFT stock at current price"
    state = graph.invoke(
             {"messages":[{ "role": "user", "content": user_input}]},
             config=config)
    print(state.get("__interrupt__"))
    
    decision = input("Do you want to Approve (yes/no): ")
    
    state = graph.invoke(Command(resume=decision),config=config)

    print(state["messages"][-1].content)

if __name__ == "__main__":
    run_chatbot()