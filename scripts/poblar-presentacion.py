#!/usr/bin/env python3
"""Carga ficticia, manual y de una sola vez. No modifica ni borra registros existentes."""
import argparse
import datetime
import os
from pathlib import Path
import re
import shlex
import shutil
import subprocess
from urllib.parse import parse_qs, urlparse

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--env-file', type=Path, help='Archivo privado de conexión; por defecto usa el entorno.')
parser.add_argument('--fecha', default='2026-12-02', help='Día de la presentación, YYYY-MM-DD.')
args = parser.parse_args()
fecha = datetime.date.fromisoformat(args.fecha)
config = dict(os.environ)
if args.env_file:
    for line in args.env_file.read_text().splitlines():
        if line.strip() and not line.lstrip().startswith('#'):
            key, sep, raw = line.partition('=')
            if not sep:
                raise SystemExit('El archivo de entorno contiene una línea inválida.')
            values = shlex.split(raw, comments=True)
            config[key.strip()] = values[0] if values else ''
for key in ['DATABASE_URL', 'DATABASE_USER', 'DATABASE_PASSWORD', 'DATABASE_SCHEMA']:
    if not config.get(key):
        raise SystemExit('Falta la variable ' + key)
schema = config['DATABASE_SCHEMA']
if not re.fullmatch(r'escuela_[a-z0-9_]+', schema):
    raise SystemExit('Esta carga solo admite un esquema escuela_...; nunca public.')
url = urlparse(config['DATABASE_URL'].removeprefix('jdbc:'))
if url.scheme != 'postgresql' or not url.hostname or url.username or url.password:
    raise SystemExit('Usa la URL JDBC PostgreSQL sin credenciales dentro de la URL.')
psql = shutil.which('psql') or '/usr/lib/postgresql/16/bin/psql'
env = dict(os.environ, PGHOST=url.hostname, PGPORT=str(url.port or 5432),
           PGDATABASE=url.path.lstrip('/'), PGUSER=config['DATABASE_USER'],
           PGPASSWORD=config['DATABASE_PASSWORD'],
           PGSSLMODE=parse_qs(url.query).get('sslmode', ['prefer'])[0])
subprocess.run([psql, '-X', '-v', 'ON_ERROR_STOP=1', '-v', 'demo_schema=' + schema,
                '-v', 'demo_fecha=' + fecha.isoformat(), '-f', str(Path(__file__).with_suffix('.sql'))],
               env=env, check=True)
