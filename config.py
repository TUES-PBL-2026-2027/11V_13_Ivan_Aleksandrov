import os

from dotenv import load_dotenv

load_dotenv()

CLIENT_ID = os.environ["CLIENT_ID"]
CLIENT_SECRET = os.environ["CLIENT_SECRET"]
TENANT_ID = os.environ["TENANT_ID"]
SECRET_KEY = os.environ.get("SECRET_KEY")
AUTHORITY = f"https://login.microsoftonline.com/{TENANT_ID}"
# REDIRECT_URI = "https://app.interfreight.cloud/getAToken"
REDIRECT_URI = os.environ.get("REDIRECT_URI", "http://localhost:8000/getAToken")
SCOPES = ["User.Read", "Mail.Read", "Files.Read.All"]
GRAPH = "https://graph.microsoft.com/v1.0"
NOTIFICATION_URL = os.environ.get("NOTIFICATION_URL")  # public HTTPS URL Graph posts to
GRAPH_CLIENT_STATE = os.environ.get("GRAPH_CLIENT_STATE")  # shared secret echoed back by Graph
