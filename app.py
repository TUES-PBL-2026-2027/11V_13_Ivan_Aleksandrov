from flask import Flask
from werkzeug.middleware.proxy_fix import ProxyFix

from auth import bp as auth_bp
from config import SECRET_KEY
from inbox import bp as inbox_bp
from onedrive import bp as files_bp
from shell import bp as shell_bp, limiter
from todos import bp as todos_bp
from webhooks import bp as webhooks_bp, start_scheduler
from zeron import bp as zeron_bp

app = Flask(__name__)
app.secret_key = SECRET_KEY
app.wsgi_app = ProxyFix(app.wsgi_app, x_for=1)  # real client IP behind Caddy
app.register_blueprint(auth_bp)
app.register_blueprint(shell_bp)
app.register_blueprint(inbox_bp)
app.register_blueprint(todos_bp)
app.register_blueprint(files_bp)
app.register_blueprint(webhooks_bp)
app.register_blueprint(zeron_bp)
limiter.init_app(app)
start_scheduler()


if __name__ == "__main__":
    app.run(port=8000, debug=True)
