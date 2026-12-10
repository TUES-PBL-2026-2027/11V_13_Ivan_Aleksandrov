from flask import Blueprint, render_template, request

from mock_zeron import ZERON_TREE, get_data
from shell import login_required

bp = Blueprint("zeron", __name__)


@bp.route("/zeron")
@login_required
def tab():
    return render_template("zeron.html", tree=ZERON_TREE)


@bp.route("/zeron/node")
def node():
    return render_template("zeron_node.html", **get_data(request.args.get("path", "")))
