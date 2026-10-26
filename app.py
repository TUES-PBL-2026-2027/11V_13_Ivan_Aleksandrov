from flask import Flask

from auth import bp as auth_bp
from config import SECRET_KEY
from inbox import bp as inbox_bp

app = Flask(__name__)
app.secret_key = SECRET_KEY
app.register_blueprint(auth_bp)
app.register_blueprint(inbox_bp)


if __name__ == "__main__":
    app.run(port=8000, debug=True)
