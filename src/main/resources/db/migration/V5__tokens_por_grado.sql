-- Nuevos cupos semanales. Se conservan la anticipación y la aprobación configuradas.
INSERT INTO politicas(clave, valor) VALUES
    ('CADETE_TOKENS', '3'),
    ('CABO_TOKENS', '4'),
    ('TENIENTE_TOKENS', '5')
ON CONFLICT (clave) DO UPDATE SET valor = EXCLUDED.valor;
