/* =====================================================
   Shawarma Durako · comportamiento común
   - Avisos (toasts), confirmaciones y preguntas propias (sin las ventanas feas del navegador)
   - enviar(): acciones sin recargar la página, con el token de seguridad
   - Botones [data-accion] y la ventana de cobro
   Todo usa "delegación de eventos": funciona también en las partes
   de la página que se recargan en tiempo real.
   ===================================================== */
(function () {
    'use strict';

    const ICONOS = '/img/iconos.svg';
    const operacionesPendientes = new Map();
    window.nuevaClave = () => {
        if (crypto.randomUUID) return crypto.randomUUID();
        return '10000000-1000-4000-8000-100000000000'.replace(/[018]/g, c =>
            (Number(c) ^ crypto.getRandomValues(new Uint8Array(1))[0] & 15 >> Number(c) / 4).toString(16));
    };

    function icono(nombre, clase) {
        return '<svg class="ic ' + (clase || '') + '" aria-hidden="true"><use href="' + ICONOS + '#' + nombre + '"></use></svg>';
    }
    window.icono = icono;

    /** 12.5 -> "S/ 12.50" */
    window.soles = function (n) {
        const v = Number(n) || 0;
        return 'S/ ' + v.toFixed(2);
    };

    /* ---------- Avisos ---------- */
    function contenedorAvisos() {
        let c = document.querySelector('.toasts');
        if (!c) {
            c = document.createElement('div');
            c.className = 'toasts';
            c.setAttribute('role', 'status');
            c.setAttribute('aria-live', 'polite');
            document.body.appendChild(c);
        }
        return c;
    }

    function cerrarAviso(toast) {
        if (!toast || toast.classList.contains('saliendo')) return;
        toast.classList.add('saliendo');
        setTimeout(() => toast.remove(), 260);
    }

    function programarCierre(toast) {
        const ms = toast.classList.contains('toast-error') ? 7000 : 4500;
        toast.style.setProperty('--dura', ms + 'ms');
        let t = setTimeout(() => cerrarAviso(toast), ms);
        toast.addEventListener('mouseenter', () => clearTimeout(t));
        toast.addEventListener('mouseleave', () => { t = setTimeout(() => cerrarAviso(toast), 2000); });
    }

    /** aviso('Guardado') o aviso('No se pudo', 'error') */
    window.aviso = function (texto, tipo) {
        const t = document.createElement('div');
        t.className = 'toast' + (tipo === 'error' ? ' toast-error' : '');
        t.innerHTML = icono(tipo === 'error' ? 'triangle-alert' : 'circle-check')
            + '<span class="toast-texto"></span>'
            + '<button type="button" class="toast-cerrar" aria-label="Cerrar">' + icono('x', 'ic-sm') + '</button>';
        t.querySelector('.toast-texto').textContent = texto;
        contenedorAvisos().appendChild(t);
        programarCierre(t);
    };

    document.addEventListener('click', e => {
        const b = e.target.closest('.toast-cerrar');
        if (b) cerrarAviso(b.closest('.toast'));
    });

    /* ---------- Enviar al servidor sin recargar ---------- */
    function token() {
        const m = document.querySelector('meta[name="_csrf"]');
        return m ? m.getAttribute('content') : '';
    }

    /**
     * POST con el token de seguridad. datos: objeto o URLSearchParams.
     * Devuelve el JSON del servidor ({ ok: true, ... }) o lanza un Error con el mensaje para la persona.
     */
    window.enviar = async function (url, datos) {
        const cuerpo = datos instanceof URLSearchParams ? new URLSearchParams(datos) : new URLSearchParams();
        if (!(datos instanceof URLSearchParams) && datos) {
            Object.entries(datos).forEach(([k, v]) => { if (v !== undefined && v !== null) cuerpo.append(k, v); });
        }
        // La clave sobrevive a una respuesta perdida y a la recarga de la pestaña.
        let pendiente = null;
        if (/\/admin\/carta\/\d+\/stock$/.test(url) || url === '/caja/pedido' || url === '/mozo/pedido' || /\/pedido\/\d+\/(cobrar|editar)$/.test(url)) {
            cuerpo.delete('_csrf');
            cuerpo.delete('operacion');
            cuerpo.sort();
            const usuario = document.querySelector('meta[name="usuario"]')?.getAttribute('content') || '';
            const firma = usuario + ':' + url + '?' + cuerpo.toString();
            const almacen = 'durako-operacion:' + firma;
            let clave = operacionesPendientes.get(almacen);
            try { clave = clave || sessionStorage.getItem(almacen); } catch (_) { /* almacenamiento restringido */ }
            if (!clave) clave = window.nuevaClave();
            operacionesPendientes.set(almacen, clave);
            try { sessionStorage.setItem(almacen, clave); } catch (_) { /* la clave sigue en esta solicitud */ }
            cuerpo.set('operacion', clave);
            pendiente = almacen;
        }
        cuerpo.set('_csrf', token());
        let r;
        try {
            r = await fetch(url, {
                method: 'POST', body: cuerpo, credentials: 'same-origin',
                headers: { 'Accept': 'application/json' }
            });
        } catch (e) {
            throw new Error('Sin conexión. Revisa el internet e inténtalo otra vez.');
        }
        if (r.redirected || r.status === 401 || r.status === 403) {
            location.href = '/login';
            throw new Error('Tu sesión terminó. Vuelve a entrar.');
        }
        let json = null;
        try { json = await r.json(); } catch (e) { /* no era JSON */ }
        if (pendiente && r.status === 400) {
            operacionesPendientes.delete(pendiente);
            try { sessionStorage.removeItem(pendiente); } catch (_) { /* almacenamiento restringido */ }
        }
        // La acción devuelve dinero ya cobrado: se pide el PIN del administrador y se reintenta
        if (json && json.pin === true && json.ok === false) {
            const pin = await window.pedirPin(json.error);
            if (pin === null) throw new Error('Operación cancelada: falta la autorización del administrador.');
            const otraVez = new URLSearchParams(cuerpo);
            otraVez.delete('_csrf');
            otraVez.delete('operacion');
            otraVez.set('pin', pin);
            return window.enviar(url, otraVez);
        }
        if (!r.ok || !json || json.ok === false) {
            throw new Error((json && json.error) || 'No se pudo completar. Inténtalo otra vez.');
        }
        if (pendiente) { operacionesPendientes.delete(pendiente); try { sessionStorage.removeItem(pendiente); } catch (_) { /* almacenamiento restringido */ } }
        return json;
    };

    /** En los diálogos, Enter en un campo confirma (no cancela). */
    function enterConfirma(d) {
        d.addEventListener('keydown', ev => {
            if (ev.key !== 'Enter' || ev.target.tagName !== 'INPUT' || ev.target.type === 'radio') return;
            ev.preventDefault();
            d.querySelector('[data-confirma]').click();
        });
    }

    /* ---------- Diálogos propios ---------- */
    let dialogo = null;
    function armarDialogo() {
        if (dialogo) return dialogo;
        dialogo = document.createElement('dialog');
        dialogo.className = 'dialogo';
        dialogo.innerHTML =
            '<form method="dialog">' +
            '<div class="dialogo-cuerpo"><h2></h2><p></p>' +
            '<div class="campo" hidden><label for="dialogo-texto"></label>' +
            '<input id="dialogo-texto" class="input" maxlength="200" autocomplete="off"></div></div>' +
            '<div class="dialogo-acciones">' +
            '<button class="btn btn-sec" value="no">Cancelar</button>' +
            '<button class="btn" value="si" data-confirma></button>' +
            '</div></form>';
        document.body.appendChild(dialogo);
        enterConfirma(dialogo);
        return dialogo;
    }

    /** confirmar('¿Anular el pedido #5?', 'Anular', true) -> Promise<boolean> */
    window.confirmar = function (texto, accion, peligro, titulo) {
        return new Promise(resolver => {
            const d = armarDialogo();
            d.querySelector('h2').textContent = titulo || '¿Seguro?';
            d.querySelector('p').textContent = texto;
            d.querySelector('.campo').hidden = true;
            const b = d.querySelector('[data-confirma]');
            b.textContent = accion || 'Sí, continuar';
            b.className = 'btn' + (peligro ? ' btn-peligro' : '');
            d.returnValue = '';
            d.onclose = () => resolver(d.returnValue === 'si');
            d.showModal();
        });
    };

    /**
     * pedirTexto('Anular #5', 'Escribe por qué', 'Motivo', 'Anular') -> Promise<string|null>
     * opciones: { valor: 'texto inicial', clave: true (se escribe oculto, solo números) }
     */
    window.pedirTexto = function (titulo, texto, etiqueta, accion, peligro, opciones) {
        const o = opciones || {};
        return new Promise(resolver => {
            const d = armarDialogo();
            d.querySelector('h2').textContent = titulo;
            d.querySelector('p').textContent = texto || '';
            const campo = d.querySelector('.campo');
            campo.hidden = false;
            campo.querySelector('label').textContent = etiqueta || '';
            const input = campo.querySelector('input');
            input.type = o.clave ? 'password' : 'text';
            input.inputMode = o.clave ? 'numeric' : 'text';
            input.autocomplete = o.clave ? 'one-time-code' : 'off';
            input.maxLength = o.clave ? 8 : 200;
            input.value = o.valor || '';
            const b = d.querySelector('[data-confirma]');
            b.textContent = accion || 'Aceptar';
            b.className = 'btn' + (peligro ? ' btn-peligro' : '');
            d.returnValue = '';
            d.onclose = () => resolver(d.returnValue === 'si' ? input.value.trim() : null);
            d.showModal();
            setTimeout(() => { input.focus(); input.select(); }, 50);
        });
    };

    /** Pide el PIN de supervisor (lo escribe el administrador en el equipo de la caja). */
    window.pedirPin = function (mensaje) {
        return pedirTexto('Autorización del administrador', mensaje || 'Esta acción necesita el PIN del administrador.',
            'PIN de supervisor', 'Autorizar', false, { clave: true });
    };

    /* ---------- Formularios normales: confirmación y anti doble toque ---------- */
    document.addEventListener('submit', e => {
        const form = e.target;
        if (e.defaultPrevented || form.method === 'dialog' || form.hasAttribute('data-editar-nota') || form.hasAttribute('data-editar-pedido') || form.hasAttribute('data-gestionar-stock')) return;
        const boton = e.submitter;
        if (form.dataset.confirmar && !form.dataset.confirmado) {
            e.preventDefault();
            confirmar(form.dataset.confirmar, form.dataset.confirmarAccion, form.hasAttribute('data-peligro')).then(ok => {
                if (!ok) return;
                form.dataset.confirmado = '1';
                form.requestSubmit(boton || undefined);
            });
            return;
        }
        if (form.dataset.enviando) { e.preventDefault(); return; }
        form.dataset.enviando = '1';
        if (boton) {
            boton.classList.add('cargando');
            setTimeout(() => { boton.disabled = true; }, 0);
        }
    });

    window.addEventListener('pageshow', () => {
        document.querySelectorAll('form[data-enviando]').forEach(f => { delete f.dataset.enviando; delete f.dataset.confirmado; });
        document.querySelectorAll('.cargando').forEach(b => { b.classList.remove('cargando'); b.disabled = false; });
    });

    /* ---------- Botones de acción sin recargar ----------
       <button data-accion data-url="/caja/pedido/5/entregar"
               data-ok="Pedido #5 entregado."             (aviso al terminar)
               data-confirmar="¿Entregar?"                (opcional)
               data-motivo="Escribe por qué se anula"     (opcional: pide un texto y lo manda como "motivo")
               data-campo="repartidor"                    (opcional: nombre del campo del texto, en lugar de "motivo")
               data-etiqueta="Quién lo lleva"             (opcional: etiqueta del campo de texto)
               data-recargar>                             (opcional: recarga la página al terminar)
       Al terminar avisa a la página con el evento "actualizar". */
    document.addEventListener('click', async e => {
        const b = e.target.closest('[data-accion]');
        if (!b || b.disabled) return;
        e.preventDefault();
        e.stopPropagation();
        const datos = {};
        if (b.dataset.revision !== undefined) datos.revision = b.dataset.revision;
        if (b.dataset.motivo) {
            const motivo = await pedirTexto(b.dataset.titulo || 'Anular pedido', b.dataset.motivo, b.dataset.etiqueta || 'Motivo',
                b.dataset.boton || 'Anular', !b.dataset.campo, { valor: b.dataset.valor || '' });
            if (motivo === null) return;
            datos[b.dataset.campo || 'motivo'] = motivo;
        } else if (b.dataset.confirmar) {
            const ok = await confirmar(b.dataset.confirmar, b.dataset.boton, b.hasAttribute('data-peligro'), b.dataset.titulo);
            if (!ok) return;
        }
        b.classList.add('cargando');
        b.disabled = true;
        try {
            const r = await enviar(b.dataset.url, datos);
            let texto = b.dataset.ok;
            if (r.devolver && Number(r.devolver) > 0) texto = (texto || 'Listo.') + ' Devuelve ' + soles(r.devolver) + ' al cliente.';
            if (texto) aviso(texto);
            if (b.hasAttribute('data-recargar')) { setTimeout(() => location.reload(), 400); return; }
            document.dispatchEvent(new CustomEvent('actualizar', { detail: { boton: b, respuesta: r } }));
        } catch (err) {
            aviso(err.message, 'error');
        } finally {
            b.classList.remove('cargando');
            b.disabled = false;
        }
    });

    /* ---------- Ventana de cobro ----------
       <button data-cobrar data-id="5" data-numero="5" data-saldo="19.50" [data-recargar]> */
    let dCobro = null;
    function armarCobro() {
        if (dCobro) return dCobro;
        dCobro = document.createElement('dialog');
        dCobro.className = 'dialogo';
        dCobro.innerHTML =
            '<form method="dialog">' +
            '<div class="dialogo-cuerpo"><h2 data-titulo>Cobrar</h2><p>Falta cobrar <strong data-saldo></strong></p>' +
            '<div class="campo"><span class="etiqueta">Cómo paga</span>' +
            '<div class="cobro-metodos" data-metodos>' +
            ['EFECTIVO:Efectivo:banknote', 'YAPE:Yape:smartphone', 'PLIN:Plin:smartphone', 'TARJETA:Tarjeta:credit-card'].map((m, i) => {
                const [v, t, ic] = m.split(':');
                return '<label><input type="radio" name="metodo" value="' + v + '"' + (i === 0 ? ' checked' : '') + '><span>' + icono(ic) + t + '</span></label>';
            }).join('') +
            '</div></div>' +
            '<div class="campo"><label for="cobro-monto">Monto a cobrar</label>' +
            '<div class="input-soles"><input id="cobro-monto" class="input num" inputmode="decimal" autocomplete="off"></div>' +
            '<span class="ayuda-chica">Si paga una parte con Yape y otra en efectivo, cobra primero una parte.</span></div>' +
            '<div class="campo" data-con-referencia hidden><label for="cobro-referencia">N° de operación <span class="ayuda-chica">(opcional)</span></label>' +
            '<input id="cobro-referencia" class="input" maxlength="40" autocomplete="off" inputmode="numeric" placeholder="Ej.: 08451236"></div>' +
            '<div class="campo" data-con-efectivo><label for="cobro-recibido">Con cuánto paga</label>' +
            '<div class="input-soles"><input id="cobro-recibido" class="input num" inputmode="decimal" autocomplete="off" placeholder="Exacto"></div>' +
            '<div class="montos-rapidos" data-rapidos></div>' +
            '<div class="vuelto"><span>Vuelto</span><strong data-vuelto>S/ 0.00</strong></div></div>' +
            '</div>' +
            '<div class="dialogo-acciones">' +
            '<button class="btn btn-sec" value="no">Cancelar</button>' +
            '<button class="btn btn-verde" value="si" data-confirma>Cobrar</button>' +
            '</div></form>';
        document.body.appendChild(dCobro);
        enterConfirma(dCobro);

        const monto = dCobro.querySelector('#cobro-monto');
        const recibido = dCobro.querySelector('#cobro-recibido');
        function metodo() { return dCobro.querySelector('input[name="metodo"]:checked').value; }
        function recalcular() {
            dCobro.querySelector('[data-con-efectivo]').hidden = metodo() !== 'EFECTIVO';
            dCobro.querySelector('[data-con-referencia]').hidden = metodo() === 'EFECTIVO';
            const m = parseFloat((monto.value || '0').replace(',', '.')) || 0;
            const r = parseFloat((recibido.value || '').replace(',', '.'));
            dCobro.querySelector('[data-vuelto]').textContent = soles(isNaN(r) ? 0 : Math.max(0, r - m));
            dCobro.querySelector('[data-rapidos]').innerHTML = billetes(m).map(v =>
                '<button type="button" data-billete="' + v + '">' + (v === m ? 'Exacto' : 'S/ ' + v) + '</button>').join('');
        }
        dCobro.addEventListener('input', recalcular);
        dCobro.addEventListener('change', recalcular);
        dCobro.addEventListener('click', ev => {
            const bb = ev.target.closest('[data-billete]');
            if (!bb) return;
            recibido.value = bb.dataset.billete;
            recalcular();
        });
        dCobro.recalcular = recalcular;
        dCobro.metodo = metodo;
        return dCobro;
    }

    /** Montos rápidos: exacto y los billetes que alcanzan. */
    function billetes(total) {
        const lista = [total];
        [10, 20, 50, 100, 200].forEach(b => { if (b > total && lista.length < 4) lista.push(b); });
        return [...new Set(lista.map(v => Math.round(v * 100) / 100))];
    }
    window.billetes = billetes;

    window.abrirCobro = function (id, numero, saldo, recargar, urlCobro) {
        const d = armarCobro();
        d.querySelector('[data-titulo]').textContent = 'Cobrar pedido #' + numero;
        d.querySelector('[data-saldo]').textContent = soles(saldo);
        d.querySelector('#cobro-monto').value = Number(saldo).toFixed(2);
        d.querySelector('#cobro-recibido').value = '';
        d.querySelector('#cobro-referencia').value = '';
        d.querySelector('input[name="metodo"][value="EFECTIVO"]').checked = true;
        d.recalcular();
        d.returnValue = '';
        d.querySelector('form').onsubmit = async ev => {
            if (d.dataset.enviando) { ev.preventDefault(); return; }
            if (ev.submitter?.value !== 'si') return;
            ev.preventDefault();
            const metodo = d.metodo();
            const boton = d.querySelector('[data-confirma]');
            d.dataset.enviando = '1';
            boton.classList.add('cargando');
            d.querySelectorAll('button').forEach(b => { b.disabled = true; });
            try {
                const r = await enviar(urlCobro || '/caja/pedido/' + id + '/cobrar', {
                    metodo,
                    monto: d.querySelector('#cobro-monto').value,
                    recibido: metodo === 'EFECTIVO' ? d.querySelector('#cobro-recibido').value : '',
                    referencia: metodo === 'EFECTIVO' ? '' : d.querySelector('#cobro-referencia').value
                });
                d.close('si');
                let texto = r.pagado ? 'Pedido #' + numero + ' cobrado.' : 'Pago registrado. Falta ' + soles(r.saldo) + '.';
                if (Number(r.vuelto) > 0) texto += ' Vuelto: ' + soles(r.vuelto) + '.';
                aviso(texto);
                if (recargar) { setTimeout(() => location.reload(), 500); return; }
                document.dispatchEvent(new CustomEvent('actualizar'));
            } catch (err) {
                aviso(err.message, 'error');
            } finally {
                delete d.dataset.enviando;
                boton.classList.remove('cargando');
                d.querySelectorAll('button').forEach(b => { b.disabled = false; });
            }
        };
        d.oncancel = ev => { if (d.dataset.enviando) ev.preventDefault(); };
        d.showModal();
        setTimeout(() => d.querySelector('#cobro-monto').select(), 50);
    };

    document.addEventListener('click', e => {
        const b = e.target.closest('[data-cobrar]');
        if (!b) return;
        e.preventDefault();
        abrirCobro(b.dataset.id, b.dataset.numero, b.dataset.saldo, b.hasAttribute('data-recargar'), b.dataset.url);
    });

    document.addEventListener('submit', async e => {
        const f = e.target.closest('[data-editar-nota]');
        if (!f) return;
        e.preventDefault();
        if (f.dataset.enviando) return;
        f.dataset.enviando = '1';
        f.querySelector('button').disabled = true;
        try {
            const r = await enviar(f.action, new URLSearchParams(new FormData(f)));
            f.elements.revision.value = r.revision;
            aviso('Nota actualizada. Cocina recibió el cambio.');
        } catch (err) { aviso(err.message, 'error'); }
        finally {
            delete f.dataset.enviando;
            f.querySelectorAll('button').forEach(b => { b.disabled = false; b.classList.remove('cargando'); });
        }
    });

    /* ---------- Tema claro / nocturno (se guarda en este equipo) ---------- */
    const TEMA = 'durako-tema';
    const oscuroDelEquipo = window.matchMedia ? window.matchMedia('(prefers-color-scheme: dark)') : null;
    window.temaGuardado = function () {
        try { return localStorage.getItem(TEMA) || 'claro'; } catch (_) { return 'claro'; }
    };
    function pintarTema() {
        const t = window.temaGuardado();
        const oscuro = t === 'oscuro' || (t === 'auto' && !!oscuroDelEquipo && oscuroDelEquipo.matches);
        if (oscuro) document.documentElement.setAttribute('data-tema', 'oscuro');
        else document.documentElement.removeAttribute('data-tema');
        document.querySelectorAll('[data-cambiar-tema]').forEach(b => b.setAttribute('aria-pressed', String(oscuro)));
        document.querySelectorAll('input[name="tema"]').forEach(i => { i.checked = i.value === t; });
    }
    window.aplicarTema = function (t) {
        try { localStorage.setItem(TEMA, t); } catch (_) { /* se aplica solo en esta pantalla */ }
        pintarTema();
    };
    if (oscuroDelEquipo && oscuroDelEquipo.addEventListener) oscuroDelEquipo.addEventListener('change', pintarTema);
    document.addEventListener('click', e => {
        if (!e.target.closest('[data-cambiar-tema]')) return;
        const oscuro = document.documentElement.getAttribute('data-tema') === 'oscuro';
        window.aplicarTema(oscuro ? 'claro' : 'oscuro');
    });
    document.addEventListener('change', e => {
        if (e.target.matches && e.target.matches('input[name="tema"]')) {
            window.aplicarTema(e.target.value);
            aviso(e.target.value === 'auto' ? 'Tema automático: sigue al equipo.' : (e.target.value === 'oscuro' ? 'Tema nocturno activado en este equipo.' : 'Tema claro activado en este equipo.'));
        }
    });

    /* ---------- Reloj ---------- */
    function actualizarReloj() {
        const ahora = new Date();
        const hh = String(ahora.getHours()).padStart(2, '0');
        const mm = String(ahora.getMinutes()).padStart(2, '0');
        document.querySelectorAll('[data-reloj]').forEach(el => { el.textContent = hh + ':' + mm; });
    }

    /* ---------- Mostrar / ocultar contraseña ---------- */
    document.addEventListener('click', e => {
        const b = e.target.closest('[data-ver-password]');
        if (!b) return;
        const input = b.parentElement.querySelector('input');
        const ver = input.type === 'password';
        input.type = ver ? 'text' : 'password';
        b.setAttribute('aria-label', ver ? 'Ocultar contraseña' : 'Mostrar contraseña');
        b.innerHTML = icono(ver ? 'eye-off' : 'eye');
    });

    /* ---------- Menú "Más", buscadores y conexión ---------- */
    document.addEventListener('click', e => {
        const abierto = document.querySelector('.nav-mas[open]');
        if (abierto && !abierto.contains(e.target)) abierto.open = false;
    });

    document.addEventListener('keydown', e => {
        const enCampo = e.target.closest && e.target.closest('input, textarea, select, [contenteditable="true"]');

        if (e.key === 'Escape') {
            const abierto = document.querySelector('.nav-mas[open]');
            if (abierto) {
                abierto.open = false;
                const resumen = abierto.querySelector('summary');
                if (resumen) resumen.focus();
            }
            if (e.target.matches && e.target.matches('[data-buscar-global]') && e.target.value) {
                e.target.value = '';
                e.target.dispatchEvent(new Event('input', { bubbles: true }));
            }
            return;
        }

        // La barra "/" lleva al buscador de la pantalla, como en las apps grandes
        if (e.key === '/' && !enCampo && !e.ctrlKey && !e.metaKey && !e.altKey) {
            const buscador = document.querySelector('[data-buscar-global]');
            if (buscador) {
                e.preventDefault();
                buscador.focus();
                buscador.select();
            }
        }
    });

    window.addEventListener('offline', () => aviso('Sin conexión. Conserva esta pantalla y reintenta al recuperar la conexión.', 'error'));
    window.addEventListener('online', () => aviso('Conexión recuperada.'));

    /* ---------- App en el celular ---------- */
    if ('serviceWorker' in navigator && location.protocol === 'https:') {
        window.addEventListener('load', () => navigator.serviceWorker.register('/sw.js').catch(() => { }));
    }

    document.addEventListener('DOMContentLoaded', () => {
        pintarTema();
        document.querySelectorAll('.toast').forEach(programarCierre);
        actualizarReloj();
        setInterval(actualizarReloj, 15000);
    });
})();
