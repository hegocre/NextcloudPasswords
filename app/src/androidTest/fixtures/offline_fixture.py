"""Loopback-only HTTPS fixture for OfflineDeviceTest on a disposable emulator."""
import json, ssl, sys, http.server, uuid, time
rows = []

class Handler(http.server.BaseHTTPRequestHandler):

    def log_message(self, *a):
        pass

    def do_GET(self):
        name = '/'.join(self.path.split('?')[0].split('/')[-2:])
        print(name if name in {'session/request', 'settings/get', 'password/list', 'password/find', 'password/create', 'folder/list'} else 'other', flush=True)
        body = self.rfile.read(int(self.headers.get('Content-Length', 0)))
        status = 200
        result = {}
        if name == 'session/request':
            result = {'challenge': {'salts': []}}
        elif name == 'password/list':
            result = rows
        elif name in ['password/find', 'folder/list']:
            result = []
        elif name == 'password/create':
            data = json.loads(body)
            assert data['label'] == 'Offline Demo'
            now = int(time.time())
            row = dict(password='', label='', username='', url='', notes='', customFields='[]', hash='', cseType='none', cseKey='', folder='', edited=1, hidden=False, favorite=False)
            row.update(data)
            row.update(id=str(uuid.uuid4()), revision='r1', created=now, updated=now, editable=True, share=None, shared=False, trashed=False, status=0, statusCode='GOOD', client='demo', sseType='none')
            rows.append(row)
            status = 201
            result = {'id': row['id'], 'revision': 'r1'}
        self.send_response(status)
        self.send_header('Content-type', 'application/json')
        self.end_headers()
        self.wfile.write(json.dumps(result).encode())
    do_POST = do_GET
    do_PATCH = do_GET
s = http.server.ThreadingHTTPServer(('127.0.0.1', 18443), Handler)
c = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
c.load_cert_chain(sys.argv[1] + '/cert', sys.argv[1] + '/priv')
s.socket = c.wrap_socket(s.socket, server_side=True)
s.serve_forever()
