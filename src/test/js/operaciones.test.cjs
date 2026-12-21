const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const { webcrypto } = require('node:crypto');
const path = require('node:path');

function entorno(fetch, restringido = false) {
    const almacen = new Map();
    const contexto = {
        window: { addEventListener() {} },
        document: { addEventListener() {}, querySelector() { return { getAttribute() { return 'token'; } }; } },
        navigator: {}, location: { protocol: 'http:' }, crypto: webcrypto,
        URLSearchParams, fetch,
        sessionStorage: {
            getItem(k) { if (restringido) throw Error('Restringido'); return almacen.get(k); },
            setItem(k, v) { if (restringido) throw Error('Restringido'); almacen.set(k, v); },
            removeItem(k) { almacen.delete(k); }
        }
    };
    vm.runInNewContext(fs.readFileSync(path.join(__dirname, '../../main/resources/static/js/app.js'), 'utf8'), contexto);
    return contexto.window.enviar;
}
const correcto = () => ({ status: 200, ok: true, json: async () => ({ ok: true }) });

test('Un reintento tras perder la conexión conserva la clave y no modifica los parámetros originales', async () => {
    const claves = [];
    const enviar = entorno(async (_, opciones) => {
        claves.push(opciones.body.get('operacion'));
        if (claves.length === 1) throw Error('Conexión perdida');
        return correcto();
    });
    const datos = new URLSearchParams({ producto: '1', cantidad: '1' });
    await assert.rejects(enviar('/caja/pedido', datos));
    await enviar('/caja/pedido', datos);
    assert.equal(claves[0], claves[1]);
    assert.equal(datos.has('operacion'), false);
    await enviar('/caja/pedido', datos);
    assert.notEqual(claves[1], claves[2]);
});

test('Sin almacenamiento disponible también conserva la clave mientras la pestaña sigue abierta', async () => {
    const claves = [];
    const enviar = entorno(async (_, opciones) => {
        claves.push(opciones.body.get('operacion'));
        if (claves.length === 1) throw Error('Conexión perdida');
        return correcto();
    }, true);
    await assert.rejects(enviar('/caja/pedido/1/cobrar', { monto: '5', metodo: 'YAPE' }));
    await enviar('/caja/pedido/1/cobrar', { metodo: 'YAPE', monto: '5' });
    assert.equal(claves[0], claves[1]);
});

test('Las claves se renuevan después de un rechazo definitivo del servidor', async () => {
    const claves = [];
    const enviar = entorno(async (_, opciones) => {
        claves.push(opciones.body.get('operacion'));
        if (claves.length === 1) return { status: 400, ok: false, json: async () => ({ ok: false, error: 'Producto agotado' }) };
        return correcto();
    });
    await assert.rejects(enviar('/caja/pedido', { producto: '1' }));
    await enviar('/caja/pedido', { producto: '1' });
    assert.notEqual(claves[0], claves[1]);
});


test('Reintentar una edición conserva su clave y revisión', async () => {
    const claves = [];
    const enviar = entorno(async (_, opciones) => {
        claves.push(opciones.body.get('operacion'));
        assert.equal(opciones.body.get('revision'), '3');
        if (claves.length === 1) throw Error('Respuesta perdida');
        return correcto();
    });
    const datos = { accion: 'QUITAR', detalleId: '12', revision: '3', motivo: 'Cliente cambió de pedido' };
    await assert.rejects(enviar('/caja/pedido/1/editar', datos));
    await enviar('/caja/pedido/1/editar', datos);
    assert.equal(claves[0], claves[1]);
});


test('Una reposición reintentada conserva su clave para no sumar dos veces', async () => {
    const claves = [];
    const enviar = entorno(async (_, opciones) => {
        claves.push(opciones.body.get('operacion'));
        if (claves.length === 1) throw Error('Respuesta perdida');
        return correcto();
    });
    const datos = { accion: 'REPONER', cantidad: '12', minimo: '3', motivo: 'Compra al proveedor' };
    await assert.rejects(enviar('http://localhost/admin/carta/5/stock', datos));
    await enviar('http://localhost/admin/carta/5/stock', datos);
    assert.ok(claves[0]); assert.equal(claves[0], claves[1]);
});


test('Un pedido del mozo reintentado no cambia su clave de operación', async () => {
    const claves = [];
    const enviar = entorno(async (_, opciones) => {
        claves.push(opciones.body.get('operacion'));
        if (claves.length === 1) throw Error('Respuesta perdida');
        return correcto();
    });
    await assert.rejects(enviar('/mozo/pedido', { producto: '1', cantidad: '1', metodo: 'YAPE' }));
    await enviar('/mozo/pedido', { producto: '1', cantidad: '1', metodo: 'YAPE' });
    assert.ok(claves[0]); assert.equal(claves[0], claves[1]);
});
