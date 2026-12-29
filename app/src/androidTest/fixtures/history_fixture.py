"""In-memory Passwords history fixture. Run with an ephemeral loopback TLS certificate."""
import http.server
import json
import ssl
import sys

current = dict(id='sample-entry', revision='r2', label='Demo', username='new',
               password='current', notes='new notes', url='https://example.org',
               status=0, statusCode='GOOD', customFields='[]', folder='root', favorite=False,
               hidden=False, trashed=False, editable=True, shared=False, share=None, hash='',
               created=100, updated=200, edited=200, cseType='none', cseKey='', sseType='none', client='demo')


class Handler(http.server.BaseHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def do_GET(self):
        route = '/'.join(self.path.split('/')[-2:])
        body = self.rfile.read(int(self.headers.get('Content-Length', 0)))
        result = {}
        status = 200
        if route == 'session/request':
            result = {'challenge': {'salts': []}}
        elif route == 'password/list':
            result = [current]
        elif route == 'password/show':
            assert json.loads(body) == {'id': current['id'], 'details': 'revisions'}
            item = {k: v for k, v in current.items() if k not in ('revision', 'share', 'shared', 'editable')}
            result = dict(id=current['id'], revision=current['revision'], revisions=[
                dict(item, id='r1', username='previous', password='old', notes='old notes'),
                dict(item, id='r2', created=200)
            ])
        elif route == 'password/update':
            data = json.loads(body)
            if data['revision'] != current['revision']:
                status = 409
            else:
                assert data['username'] == 'previous'
                assert all(current[k] == v for k, v in data.items() if k != 'username')
                current.update(username=data['username'], revision='r3')
        self.send_response(status)
        self.send_header('Content-type', 'application/json')
        self.end_headers()
        self.wfile.write(json.dumps(result).encode())
        print(self.command, status, flush=True)

    do_POST = do_GET
    do_PATCH = do_GET


server = http.server.ThreadingHTTPServer(('127.0.0.1', 18443), Handler)
context = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
context.load_cert_chain(sys.argv[1] + '/cert', sys.argv[1] + '/priv')
server.socket = context.wrap_socket(server.socket, server_side=True)
server.serve_forever()
