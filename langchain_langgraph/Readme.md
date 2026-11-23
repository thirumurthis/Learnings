## scaffolding the environment with uv python package manager 


Navitage to the directory and issue below command, which will create bunch of files with version, toml, src, etc.

```sh
uv init .
```

Add pacakages using below command, below adds py package to read env values.
After executing the toml file will be uopdated with the version along with uv.lock file.

```sh
uv add python-dotenv langgraph "langchain[anthropic]" ipykernel langsmith
uv add python-dotenv langgraph "langchain[ollama]" ipykernel langsmith
```

Create a .env file to store the enviornment variables within the workspace

Run the ollama desktop, select the model to install and run using `ollama`
