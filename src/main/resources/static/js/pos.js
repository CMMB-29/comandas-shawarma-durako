/* =====================================================
   Shawarma Durako · caja (nuevo pedido)
   El pedido se arma en esta pantalla y se envía de una vez.
   Los precios que se ven aquí son solo para mostrar: el servidor
   vuelve a calcular todo con los precios de la carta.
   Si se recarga la página por error, el pedido en curso no se pierde.
   ===================================================== */
(function () {
    'use strict';

    const pos = document.getElementById('pos');
    if (!pos) return;

    const panel = document.getElementById('pedido-panel');
    const datosCliente = pos.querySelector('[data-datos-cliente]');
    const hoja = document.getElementById('hoja');
    const conf = document.getElementById('confirmacion');
    const GUARDADO = 'durako-pedido-en-curso:' + (pos.dataset.base || '/caja') + ':' + (pos.dataset.usuario || '');
    const MAXIMO = 50;

    /** Todo en céntimos para que las sumas no fallen: 2.50 -> 250 */
    const cent = v => Math.round((parseFloat(String(v === undefined || v === null ? '' : v).replace(',', '.')) || 0) * 100);
    const fmt = c => 'S/ ' + (c / 100).toFixed(2);
    const $ = sel => document.querySelector(sel);

    /** Cada línea: { id, tipo, nombre, precio, cantidad, adicionales:[{id,nombre,precio}], salsas:[...], sin:[], nota } */
    let lineas = [];
    let editando = -1;          // índice de la línea que se está cambiando en la hoja
    let enHoja = null;          // el shawarma que está abierto en la hoja
    let cantidadHoja = 1;
    let modoAgotados = false;
    /** Descuento del pedido en curso: { tipo: 'MONTO' | 'PORCENTAJE', valor: '10', motivo: '...' } o null */
    let descuento = null;

    // ---------- Ayudas ----------
    function separar(texto) {
        const partes = [];
        (texto || '').split(/,|;|\n|\s+y\s+/).forEach(p => {
            const t = p.trim().replace(/\.$/, '').trim();
            if (t && !partes.some(x => x.toLowerCase() === t.toLowerCase())) partes.push(t);
        });
        return partes;
    }

    function el(tag, clase, texto) {
        const e = document.createElement(tag);
        if (clase) e.className = clase;
        if (texto !== undefined && texto !== null) e.textContent = texto;
        return e;
    }

    function boton(clase, icono, texto, etiqueta) {
        const b = el('button', clase);
        b.type = 'button';
        b.innerHTML = window.icono(icono, 'ic-sm');
        if (texto) b.appendChild(document.createTextNode(texto));
        if (etiqueta) b.setAttribute('aria-label', etiqueta);
        return b;
    }

    function claveDe(l) {
        return [l.id,
            l.adicionales.map(a => a.id).sort().join('.'),
            l.salsas.map(s => s.id).sort().join('.'),
            l.sin.map(s => s.toLowerCase()).sort().join('.'),
            (l.nota || '').trim().toLowerCase()].join('|');
    }

    const precioUnidad = l => l.precio + l.adicionales.reduce((s, a) => s + a.precio, 0) + l.salsas.reduce((s, a) => s + a.precio, 0);
    const subtotal = () => lineas.reduce((s, l) => s + precioUnidad(l) * l.cantidad, 0);
    const tipoPedido = () => (document.querySelector('input[name="tipo"]:checked') || {}).value || 'AQUI';
    /** EFECTIVO, YAPE, PLIN, TARJETA, DESPUES o '' si todavía no eligió. */
    const metodo = () => (document.querySelector('input[name="metodo"]:checked') || {}).value || '';
    const costoDelivery = () => tipoPedido() === 'DELIVERY' ? cent($('#p-delivery').value) : 0;
    /** El descuento en céntimos (igual que el servidor: nunca más que lo pedido). */
    function descuentoCent() {
        if (!descuento) return 0;
        const s = subtotal();
        const v = parseFloat(String(descuento.valor).replace(',', '.')) || 0;
        const c = descuento.tipo === 'PORCENTAJE' ? Math.round(s * v / 100) : Math.round(v * 100);
        return Math.max(0, Math.min(s, c));
    }
    const total = () => subtotal() - descuentoCent() + costoDelivery();
    /** Con total cero (cortesía completa) no hay nada que cobrar. */
    const necesitaMetodo = () => total() > 0;

    function botonProducto(id) {
        return pos.querySelector('[data-producto]:not([data-extra])[data-id="' + id + '"]');
    }

    function contieneProducto(linea, id) {
        return linea.id === id || linea.adicionales.some(a => a.id === id) || linea.salsas.some(s => s.id === id);
    }

    function hayStockPara(linea, unidades, excluir = -1) {
        for (const item of [linea, ...linea.adicionales, ...linea.salsas]) {
            const b = pos.querySelector('[data-producto][data-id="' + item.id + '"]');
            if (!b || b.dataset.stock === undefined) continue;
            const enPedido = lineas.reduce((suma, otra, i) =>
                suma + (i !== excluir && contieneProducto(otra, item.id) ? otra.cantidad : 0), 0);
            if (enPedido + unidades > Number(b.dataset.stock)) {
                aviso('Quedan ' + b.dataset.stock + ' unidades de ' + b.dataset.nombre + '. Revisa la cantidad del pedido.', 'error');
                return false;
            }
        }
        return true;
    }

    let actualizandoStock = false;
    async function actualizarStock() {
        if (actualizandoStock || document.hidden) return;
        actualizandoStock = true;
        try {
            const respuesta = await fetch(pos.dataset.urlStock || '/caja/carta/stock', { credentials: 'same-origin', headers: { Accept: 'application/json' } });
            if (!respuesta.ok || respuesta.redirected) return;
            const datos = await respuesta.json(); let bajas = 0;
            for (const producto of datos.productos || []) {
                const b = pos.querySelector('[data-producto][data-id="' + producto.id + '"]');
                if (!b) continue;
                const extra = hoja.querySelector('input[type="checkbox"][name="salsa"][value="' + producto.id + '"], input[name="adicional"][value="' + producto.id + '"]');
                if (extra) {
                    extra.disabled = !producto.disponible;
                    extra.closest('label').querySelector('[data-porciones]').textContent = producto.stock === null ? '' : 'Quedan ' + producto.stock;
                }
                if (producto.stock === null) delete b.dataset.stock; else b.dataset.stock = producto.stock;
                b.dataset.disponible = String(producto.disponible);
                b.classList.toggle('agotado', !producto.disponible);
                const agotado = b.querySelector('[data-tag-agotado]'); if (agotado) agotado.hidden = producto.disponible;
                const etiqueta = b.querySelector('[data-stock-texto]');
                const baja = producto.stock !== null && producto.stock <= producto.minimo;
                if (baja) bajas++;
                if (etiqueta) { etiqueta.textContent = producto.stock === null ? '' : producto.stock + ' disponibles' + (baja ? ' · Reponer' : ''); etiqueta.classList.toggle('stock-aviso', baja); }
            }
            const alerta = pos.querySelector('[data-alerta-stock]');
            if (alerta) { alerta.hidden = bajas === 0; alerta.textContent = bajas + ' producto(s) con existencias bajas. Revisa su reposición.'; }
        } catch (_) { /* El servidor vuelve a validar existencias al registrar el pedido. */ }
        finally { actualizandoStock = false; }
    }

    // ---------- Buscar y filtrar la carta ----------
    const buscador = document.getElementById('buscar-producto');
    const filtrosCarta = [...pos.querySelectorAll('[data-filtro-carta]')];
    let categoriaCarta = 'TODO';

    function normalizar(texto) {
        return String(texto || '')
            .toLowerCase()
            .normalize('NFD')
            .replace(/[\u0300-\u036f]/g, '')
            .trim();
    }

    function aplicarFiltroCarta() {
        const consulta = normalizar(buscador ? buscador.value : '');
        let visibles = 0;

        pos.querySelectorAll('[data-seccion-carta]').forEach(seccion => {
            const tipo = seccion.dataset.seccionCarta;
            let enSeccion = 0;

            seccion.querySelectorAll('[data-producto]').forEach(b => {
                const coincideTipo = categoriaCarta === 'TODO' || tipo === categoriaCarta;
                const texto = normalizar((b.dataset.nombre || '') + ' ' + (b.dataset.lleva || ''));
                const visible = coincideTipo && (!consulta || texto.includes(consulta));
                b.hidden = !visible;
                if (visible) { enSeccion++; visibles++; }
            });

            if (seccion.hasAttribute('data-solo-agotados')) {
                seccion.hidden = !modoAgotados || enSeccion === 0;
            } else if (seccion.querySelector('[data-producto]')) {
                seccion.hidden = enSeccion === 0;
            }
        });

        const sinResultados = pos.querySelector('[data-sin-resultados-carta]');
        if (sinResultados) sinResultados.hidden = visibles > 0 || modoAgotados;
    }

    if (buscador) buscador.addEventListener('input', aplicarFiltroCarta);

    pos.addEventListener('click', e => {
        const filtro = e.target.closest('[data-filtro-carta]');
        if (!filtro) return;
        categoriaCarta = filtro.dataset.filtroCarta;
        filtrosCarta.forEach(b => b.classList.toggle('activo', b === filtro));
        aplicarFiltroCarta();
    });

    // Vaciar el pedido de una vez
    pos.addEventListener('click', async e => {
        if (!e.target.closest('[data-vaciar]')) return;
        if (lineas.length === 0) {
            aviso('El pedido ya está vacío.');
            return;
        }
        const ok = await window.confirmar('Se quitarán todos los productos del pedido.', 'Vaciar pedido', true, '¿Vaciar el pedido?');
        if (!ok) return;
        lineas = [];
        cambio();
        aviso('Pedido vacío. Puedes empezar de nuevo.');
    });

    // ---------- Agregar ----------
    function agregar(linea, posicion) {
        if (!hayStockPara(linea, linea.cantidad, posicion)) return false;
        if (posicion >= 0) lineas.splice(posicion, 1);
        const clave = claveDe(linea);
        const igual = lineas.findIndex(x => claveDe(x) === clave);
        if (igual >= 0) {
            lineas[igual].cantidad = Math.min(MAXIMO, lineas[igual].cantidad + linea.cantidad);
        } else if (posicion >= 0) {
            lineas.splice(posicion, 0, linea);
        } else {
            lineas.push(linea);
        }
        cambio();
        return true;
    }

    document.addEventListener('click', e => {
        const b = e.target.closest('[data-producto]');
        if (!b || !pos.contains(b)) return;
        if (modoAgotados) { cambiarAgotado(b); return; }
        if (b.dataset.extra !== undefined) return;
        if (b.dataset.disponible !== 'true') {
            aviso(b.dataset.nombre + ' está agotado.', 'error');
            return;
        }
        if (b.dataset.tipo === 'SHAWARMA') {
            abrirHoja(b, -1);
        } else {
            const agregada = agregar({
                id: Number(b.dataset.id), tipo: b.dataset.tipo, nombre: b.dataset.nombre,
                precio: cent(b.dataset.precio), cantidad: 1, adicionales: [], salsas: [], sin: [], nota: ''
            }, -1);
            if (agregada !== false) aviso(b.dataset.nombre + ' agregado.');
        }
    });

    // ---------- La hoja para armar un shawarma ----------
    function abrirHoja(b, indice) {
        const l = indice >= 0 ? lineas[indice] : null;
        enHoja = {
            id: Number(b ? b.dataset.id : l.id),
            nombre: b ? b.dataset.nombre : l.nombre,
            precio: b ? cent(b.dataset.precio) : l.precio,
            lleva: separar(b ? b.dataset.lleva : '')
        };
        editando = indice;
        cantidadHoja = l ? l.cantidad : 1;

        hoja.querySelector('[data-hoja-nombre]').textContent = enHoja.nombre;
        const desc = b ? b.querySelector('.producto-lleva') : null;
        hoja.querySelector('[data-hoja-lleva]').textContent = desc ? desc.textContent : '';

        // Lo que se puede quitar
        const sin = hoja.querySelector('[data-hoja-sin]');
        sin.innerHTML = '';
        enHoja.lleva.forEach(ing => {
            const chip = el('label', 'chip chip-quitar');
            const input = el('input');
            input.type = 'checkbox';
            input.name = 'sin';
            input.value = ing;
            input.checked = !!(l && l.sin.some(s => s.toLowerCase() === ing.toLowerCase()));
            chip.appendChild(input);
            chip.appendChild(el('span', '', ing));
            sin.appendChild(chip);
        });
        hoja.querySelector('[data-bloque-sin]').hidden = enHoja.lleva.length === 0;

        hoja.querySelectorAll('input[name="salsa"]').forEach(i => {
            i.checked = !!(l && l.salsas.some(s => s.id === Number(i.value)));
        });
        hoja.querySelectorAll('input[name="adicional"]').forEach(i => {
            i.checked = !!(l && l.adicionales.some(a => a.id === Number(i.value)));
        });
        $('#hoja-nota').value = l ? l.nota : '';
        hoja.querySelector('[data-hoja-agregar]').textContent = l ? 'Guardar cambios' : 'Agregar al pedido';
        totalHoja();
        hoja.showModal();
        hoja.querySelector('.hoja-cuerpo').scrollTop = 0;
    }

    function elegidos(nombre) {
        return [...hoja.querySelectorAll('input[name="' + nombre + '"]:checked')].map(i => ({
            id: Number(i.value), nombre: i.dataset.nombre, precio: cent(i.dataset.precio)
        }));
    }

    function lineaDeHoja() {
        return {
            id: enHoja.id, tipo: 'SHAWARMA', nombre: enHoja.nombre, precio: enHoja.precio,
            cantidad: cantidadHoja,
            adicionales: elegidos('adicional'),
            salsas: elegidos('salsa'),
            sin: [...hoja.querySelectorAll('input[name="sin"]:checked')].map(i => i.value),
            nota: $('#hoja-nota').value.trim()
        };
    }

    function totalHoja() {
        if (!enHoja) return;
        const l = lineaDeHoja();
        hoja.querySelector('[data-hoja-cantidad]').textContent = cantidadHoja;
        hoja.querySelector('[data-hoja-total]').textContent = fmt(precioUnidad(l) * cantidadHoja);
        hoja.querySelector('[data-hoja-por]').textContent = cantidadHoja === 1 ? 'Por 1 shawarma' : 'Por ' + cantidadHoja + ' shawarmas';
        hoja.querySelector('[data-paso="-1"]').disabled = cantidadHoja <= 1;
        hoja.querySelector('[data-paso="1"]').disabled = cantidadHoja >= MAXIMO;
    }

    hoja.addEventListener('change', totalHoja);
    hoja.addEventListener('click', e => {
        const paso = e.target.closest('[data-paso]');
        if (paso) {
            cantidadHoja = Math.max(1, Math.min(MAXIMO, cantidadHoja + Number(paso.dataset.paso)));
            totalHoja();
            return;
        }
        if (e.target.closest('[data-hoja-agregar]')) {
            const l = lineaDeHoja();
            const eraCambio = editando >= 0;
            if (!agregar(l, editando)) return;
            hoja.close();
            aviso(l.cantidad + ' ' + l.nombre + (eraCambio ? ' actualizado.' : ' agregado.'));
            return;
        }
        // Tocar fuera de la hoja la cierra
        if (e.target === hoja) hoja.close();
    });
    hoja.addEventListener('keydown', e => {
        if (e.key === 'Enter' && e.target.tagName === 'INPUT' && e.target.type === 'text') {
            e.preventDefault();
            hoja.querySelector('[data-hoja-agregar]').click();
        }
    });
    hoja.addEventListener('close', () => { enHoja = null; editando = -1; });

    // ---------- Dibujar el pedido ----------
    function dibujarLineas() {
        const caja = pos.querySelector('[data-lineas]');
        caja.innerHTML = '';
        lineas.forEach((l, i) => {
            const fila = el('div', 'pedido-linea');
            fila.appendChild(el('span', 'linea-cant num', l.cantidad));

            const cuerpo = el('div', 'linea-cuerpo');
            const nombre = el('p', 'linea-nombre');
            nombre.appendChild(el('strong', '', l.nombre));
            cuerpo.appendChild(nombre);
            if (l.sin.length) cuerpo.appendChild(el('p', 'linea-sin', 'Sin ' + l.sin.join(', ').toLowerCase()));
            if (l.salsas.length) cuerpo.appendChild(el('p', 'linea-salsas', l.salsas.map(s => s.nombre).join(', ')));
            if (l.adicionales.length) {
                const ad = el('p', 'linea-adicionales');
                l.adicionales.forEach(a => ad.appendChild(el('span', 'adicional', '+ ' + a.nombre)));
                cuerpo.appendChild(ad);
            }
            if (l.nota) cuerpo.appendChild(el('p', 'linea-nota', l.nota));

            const acciones = el('div', 'linea-acciones');
            const menos = boton('btn btn-sec btn-peq btn-icono', l.cantidad > 1 ? 'minus' : 'trash-2', '', l.cantidad > 1 ? 'Uno menos' : 'Quitar');
            menos.dataset.menos = i;
            const mas = boton('btn btn-sec btn-peq btn-icono', 'plus', '', 'Uno más');
            mas.dataset.mas = i;
            mas.disabled = l.cantidad >= MAXIMO;
            acciones.appendChild(menos);
            acciones.appendChild(mas);
            if (l.tipo === 'SHAWARMA') {
                const editar = boton('btn btn-sec btn-peq', 'pencil', 'Cambiar');
                editar.dataset.editar = i;
                acciones.appendChild(editar);
            }
            cuerpo.appendChild(acciones);
            fila.appendChild(cuerpo);
            fila.appendChild(el('span', 'linea-precio num', fmt(precioUnidad(l) * l.cantidad)));
            caja.appendChild(fila);
        });
        pos.querySelector('[data-vacio]').hidden = lineas.length > 0;
    }

    function dibujarTotales() {
        const items = lineas.reduce((s, l) => s + l.cantidad, 0);
        const t = total();
        pos.querySelector('[data-subtotal]').textContent = fmt(subtotal());
        // Si no hay cobro de delivery, el subtotal es igual al total: no hace falta repetirlo
        pos.querySelector('[data-fila-subtotal]').hidden = costoDelivery() === 0;
        pos.querySelector('[data-fila-delivery]').hidden = tipoPedido() !== 'DELIVERY';
        pos.querySelector('[data-total-delivery]').textContent = costoDelivery() === 0 ? 'Gratis' : fmt(costoDelivery());
        pos.querySelector('[data-total]').textContent = fmt(t);
        pos.querySelector('[data-cuenta-items]').textContent = items === 0 ? 'Vacío' : (items === 1 ? '1 producto' : items + ' productos');
        const desc = descuentoCent();
        pos.querySelector('[data-fila-descuento]').hidden = desc === 0;
        pos.querySelector('[data-fila-subtotal]').hidden = costoDelivery() === 0 && desc === 0;
        pos.querySelector('[data-total-descuento]').textContent = '− ' + fmt(desc);
        pos.querySelector('[data-descuento-texto]').textContent = descuento
            ? (desc >= subtotal() && desc > 0 ? 'Cortesía' : 'Descuento') + (descuento.tipo === 'PORCENTAJE' ? ' ' + descuento.valor + ' %' : '')
            : 'Descuento';
        const botonDesc = pos.querySelector('[data-abrir-descuento]');
        if (botonDesc) {
            botonDesc.disabled = items === 0;
            botonDesc.querySelector('[data-descuento-boton]').textContent = descuento ? 'Cambiar descuento' : 'Descuento o cortesía';
        }

        // Cuántos hay de cada producto (la bolita negra en la tarjeta)
        const porProducto = {};
        lineas.forEach(l => { porProducto[l.id] = (porProducto[l.id] || 0) + l.cantidad; });
        pos.querySelectorAll('[data-producto]:not([data-extra])').forEach(b => {
            const n = porProducto[b.dataset.id] || 0;
            const bolita = b.querySelector('[data-en-pedido]');
            if (bolita) { bolita.hidden = n === 0; bolita.textContent = n; }
        });

        // Barra de abajo (celular)
        const barra = pos.querySelector('[data-abrir-pedido]');
        barra.hidden = items === 0;
        pos.querySelector('[data-barra-texto]').textContent = items === 1 ? 'Ver pedido (1)' : 'Ver pedido (' + items + ')';
        pos.querySelector('[data-barra-total]').textContent = fmt(t);

        // Cobro
        const m = metodo();
        const cobrar = necesitaMetodo();
        pos.querySelector('[data-metodos]').hidden = !cobrar;
        pos.querySelector('[data-solo-efectivo]').hidden = !cobrar || m !== 'EFECTIVO';
        pos.querySelector('[data-solo-despues]').hidden = !cobrar || m !== 'DESPUES';
        pos.querySelector('[data-solo-digital]').hidden = !cobrar || !['YAPE', 'PLIN', 'TARJETA'].includes(m);
        const elige = pos.querySelector('[data-elige-metodo]');
        elige.hidden = items === 0 || (cobrar && m !== '');
        elige.textContent = cobrar ? 'Elige cómo paga antes de enviar.' : 'Cortesía: no hay nada que cobrar.';
        elige.classList.toggle('cortesia', !cobrar);
        const recibido = $('#p-recibido').value.trim();
        const vuelto = recibido ? cent(recibido) - t : 0;
        const vueltoEl = pos.querySelector('[data-vuelto]');
        vueltoEl.textContent = vuelto < 0 ? 'Falta ' + fmt(-vuelto) : fmt(Math.max(0, vuelto));
        vueltoEl.style.color = vuelto < 0 ? 'var(--rojo)' : '';
        const rapidos = pos.querySelector('[data-rapidos]');
        rapidos.innerHTML = '';
        if (t > 0) {
            window.billetes(t / 100).forEach(v => {
                const b = el('button', '', Math.abs(v * 100 - t) < 1 ? 'Exacto' : 'S/ ' + v);
                b.type = 'button';
                b.dataset.billete = v;
                rapidos.appendChild(b);
            });
        }

        const enviar = pos.querySelector('[data-enviar]');
        enviar.disabled = items === 0 || (cobrar && m === '');
        const vaACocina = lineas.some(l => l.tipo === 'SHAWARMA');
        enviar.textContent = (items === 0 ? 'Enviar pedido' : (vaACocina ? 'Enviar a cocina ' : 'Registrar ') + fmt(t));
    }

    function cambio() {
        dibujarLineas();
        dibujarTotales();
        refrescarCorte();
        guardar();
    }

    /** Marca si el cuerpo del pedido tiene contenido cortado arriba o abajo. */
    const cuerpoPedido = pos.querySelector('.pedido-cuerpo');
    function refrescarCorte() {
        if (!cuerpoPedido) return;
        const alto = cuerpoPedido.clientHeight;
        const total = cuerpoPedido.scrollHeight;
        cuerpoPedido.classList.toggle('corte-arriba', cuerpoPedido.scrollTop > 2);
        cuerpoPedido.classList.toggle('corte-abajo', cuerpoPedido.scrollTop + alto < total - 2);
    }
    if (cuerpoPedido) {
        cuerpoPedido.addEventListener('scroll', refrescarCorte, { passive: true });
        window.addEventListener('resize', refrescarCorte);
        if (typeof ResizeObserver === 'function') new ResizeObserver(refrescarCorte).observe(cuerpoPedido);
    }
    if (datosCliente) datosCliente.addEventListener('toggle', () => requestAnimationFrame(refrescarCorte));

    /** Resume en el bloque plegable lo que ya se escribió (cliente, dirección, nota). */
    function actualizarResumenCliente() {
        if (!datosCliente) return;
        const texto = sel => { const c = $(sel); return c ? c.value.trim() : ''; };
        const partes = [];
        if (texto('#p-cliente')) partes.push(texto('#p-cliente'));
        if (tipoPedido() === 'DELIVERY' && texto('#p-direccion')) partes.push(texto('#p-direccion'));
        if (texto('#p-nota')) partes.push('Nota: ' + texto('#p-nota'));
        const resumen = datosCliente.querySelector('[data-resumen-datos]');
        resumen.textContent = partes.join(' · ');
        resumen.hidden = partes.length === 0;
    }

    pos.addEventListener('click', e => {
        const menos = e.target.closest('[data-menos]');
        const mas = e.target.closest('[data-mas]');
        const editar = e.target.closest('[data-editar]');
        if (menos) {
            const i = Number(menos.dataset.menos);
            if (lineas[i].cantidad > 1) lineas[i].cantidad--;
            else lineas.splice(i, 1);
            cambio();
        } else if (mas) {
            const i = Number(mas.dataset.mas);
            if (!hayStockPara(lineas[i], 1)) return;
            lineas[i].cantidad = Math.min(MAXIMO, lineas[i].cantidad + 1);
            cambio();
        } else if (editar) {
            const i = Number(editar.dataset.editar);
            abrirHoja(botonProducto(lineas[i].id), i);
        }
        const billete = e.target.closest('[data-billete]');
        if (billete && pos.contains(billete)) {
            $('#p-recibido').value = billete.dataset.billete;
            dibujarTotales();
        }
        const delivery = e.target.closest('[data-delivery]');
        if (delivery) {
            $('#p-delivery').value = Number(delivery.dataset.delivery).toFixed(2);
            dibujarTotales();
            guardar();
        }
        if (e.target.closest('[data-abrir-pedido]')) panel.classList.add('abierto');
        if (e.target.closest('[data-cerrar-pedido]')) panel.classList.remove('abierto');
    });

    pos.addEventListener('input', e => {
        if (e.target.matches('#p-recibido, #p-delivery')) dibujarTotales();
        if (e.target.matches('[data-dato]')) { actualizarResumenCliente(); guardar(); }
    });
    pos.addEventListener('change', e => {
        if (e.target.name === 'tipo') {
            pos.querySelectorAll('[data-solo-delivery]').forEach(c => { c.hidden = tipoPedido() !== 'DELIVERY'; });
            // El delivery necesita dirección y teléfono: el bloque se abre solo
            if (tipoPedido() === 'DELIVERY') abrirDatos();
            dibujarTotales();
            actualizarResumenCliente();
            guardar();
        }
        if (e.target.name === 'metodo') dibujarTotales();
    });

    // ---------- Enviar ----------
    pos.querySelector('[data-enviar]').addEventListener('click', async e => {
        const b = e.currentTarget;
        if (lineas.length === 0) return;
        const tipo = tipoPedido();
        if (tipo === 'DELIVERY' && !$('#p-direccion').value.trim()) {
            aviso('Escribe la dirección del delivery.', 'error');
            $('#p-direccion').focus();
            return;
        }
        const m = necesitaMetodo() ? metodo() : 'DESPUES';
        if (!m) {
            aviso('Elige cómo paga: efectivo, Yape, Plin, tarjeta o después.', 'error');
            return;
        }
        const recibido = $('#p-recibido').value.trim();
        if (m === 'EFECTIVO' && recibido && cent(recibido) < total()) {
            aviso('Con ' + fmt(cent(recibido)) + ' no alcanza: son ' + fmt(total()) + '.', 'error');
            $('#p-recibido').focus();
            return;
        }

        const datos = new URLSearchParams();
        datos.append('tipo', tipo);
        ['cliente', 'telefono', 'direccion', 'nota'].forEach(campo => {
            datos.append(campo, $('#p-' + campo).value.trim());
        });
        datos.append('costoDelivery', tipo === 'DELIVERY' ? (costoDelivery() / 100).toFixed(2) : '0');
        datos.append('metodo', m === 'DESPUES' ? '' : m);
        datos.append('recibido', m === 'EFECTIVO' ? recibido : '');
        datos.append('referencia', ['YAPE', 'PLIN', 'TARJETA'].includes(m) ? $('#p-referencia').value.trim() : '');
        if (descuento && descuentoCent() > 0) {
            datos.append('descuentoTipo', descuento.tipo);
            datos.append('descuentoValor', String(descuento.valor).replace(',', '.'));
            datos.append('descuentoMotivo', descuento.motivo);
        }
        lineas.forEach(l => {
            datos.append('producto', l.id);
            datos.append('cantidad', l.cantidad);
            datos.append('adicionales', l.adicionales.map(a => a.id).join(','));
            datos.append('salsas', l.salsas.map(s => s.id).join(','));
            datos.append('sin', l.sin.join('|'));
            datos.append('notaLinea', l.nota || '');
        });

        b.classList.add('cargando');
        b.disabled = true;
        try {
            const r = await enviar(pos.dataset.urlPedido || '/caja/pedido', datos);
            const vaACocina = lineas.some(l => l.tipo === 'SHAWARMA');
            mostrarConfirmacion(r, vaACocina);
            limpiar();
        } catch (err) {
            aviso(err.message, 'error');
        } finally {
            b.classList.remove('cargando');
            dibujarTotales();
        }
    });

    function mostrarConfirmacion(r, vaACocina) {
        conf.querySelector('[data-conf-numero]').textContent = '#' + r.numero;
        conf.querySelector('[data-conf-texto]').textContent = vaACocina
            ? 'Enviado a la cocina. Dile al cliente su número.'
            : 'Solo bebidas: listo para entregar.';
        const vuelto = Number(r.vuelto) || 0;
        conf.querySelector('[data-conf-vuelto-fila]').hidden = vuelto <= 0;
        conf.querySelector('[data-conf-vuelto]').textContent = window.soles(vuelto);
        const falta = conf.querySelector('[data-conf-falta]');
        falta.hidden = !!r.pagado;
        falta.textContent = 'Falta cobrar ' + window.soles(r.total) + (pos.dataset.base === '/mozo' ? '. Puedes cobrarlo desde Mis pedidos.' : '. Se cobra desde Pedidos.');
        const base = (pos.dataset.base || '/caja') + '/pedido/' + r.id;
        conf.querySelector('[data-conf-pedido]').href = base;
        conf.showModal();
    }

    // ---------- Descuento o cortesía ----------
    const dDesc = document.getElementById('dialogo-descuento');
    if (dDesc) {
        const valor = dDesc.querySelector('#desc-valor');
        const motivo = dDesc.querySelector('#desc-motivo');
        const tipoDesc = () => dDesc.querySelector('input[name="descTipo"]:checked').value;
        function vistaDescuento() {
            const porcentaje = tipoDesc() === 'PORCENTAJE';
            dDesc.querySelector('[data-desc-etiqueta]').textContent = porcentaje ? 'Porcentaje a descontar' : 'Monto a descontar';
            dDesc.querySelector('[data-desc-soles]').classList.toggle('input-porcentaje', porcentaje);
            const antes = descuento;
            descuento = { tipo: tipoDesc(), valor: valor.value || '0', motivo: '' };
            const c = descuentoCent();
            descuento = antes;
            dDesc.querySelector('[data-desc-vista]').textContent = c > 0
                ? 'Se descuenta ' + fmt(c) + ' de ' + fmt(subtotal()) + (c >= subtotal() ? ' (cortesía completa).' : '.')
                : '';
        }
        pos.addEventListener('click', e => {
            if (!e.target.closest('[data-abrir-descuento]')) return;
            const t = descuento ? descuento.tipo : 'MONTO';
            dDesc.querySelector('input[name="descTipo"][value="' + t + '"]').checked = true;
            valor.value = descuento ? descuento.valor : '';
            motivo.value = descuento ? descuento.motivo : '';
            dDesc.querySelector('[data-desc-quitar]').hidden = !descuento;
            vistaDescuento();
            dDesc.showModal();
            setTimeout(() => valor.focus(), 50);
        });
        dDesc.addEventListener('input', vistaDescuento);
        dDesc.addEventListener('change', vistaDescuento);
        dDesc.addEventListener('click', e => {
            const rapido = e.target.closest('[data-desc-rapido]');
            if (rapido) {
                const [t, v] = rapido.dataset.descRapido.split(':');
                dDesc.querySelector('input[name="descTipo"][value="' + t + '"]').checked = true;
                valor.value = v;
                if (v === '100' && !motivo.value) motivo.value = 'Cortesía';
                vistaDescuento();
                motivo.focus();
                return;
            }
            if (e.target.closest('[data-desc-quitar]')) {
                descuento = null;
                dDesc.close();
                cambio();
                aviso('Se quitó el descuento.');
                return;
            }
            if (e.target.closest('[data-desc-aplicar]')) {
                const v = parseFloat(valor.value.replace(',', '.'));
                if (!(v > 0)) { aviso('Escribe cuánto se descuenta.', 'error'); valor.focus(); return; }
                if (tipoDesc() === 'PORCENTAJE' && v > 100) { aviso('El descuento puede ser de hasta 100 %.', 'error'); return; }
                if (tipoDesc() === 'MONTO' && Math.round(v * 100) > subtotal()) { aviso('El descuento no puede ser mayor que lo pedido.', 'error'); return; }
                if (motivo.value.trim().length < 3) { aviso('Escribe el motivo del descuento.', 'error'); motivo.focus(); return; }
                descuento = { tipo: tipoDesc(), valor: valor.value.replace(',', '.'), motivo: motivo.value.trim() };
                dDesc.close();
                cambio();
                aviso('Descuento de ' + fmt(descuentoCent()) + ' aplicado.');
            }
        });
        dDesc.addEventListener('keydown', e => {
            if (e.key === 'Enter' && e.target.tagName === 'INPUT') { e.preventDefault(); dDesc.querySelector('[data-desc-aplicar]').click(); }
        });
    }

    // ---------- Cliente frecuente: con el teléfono se completa nombre y dirección ----------
    let buscandoCliente = null;
    const telefonoInput = $('#p-telefono');
    if (telefonoInput) {
        telefonoInput.addEventListener('input', () => {
            clearTimeout(buscandoCliente);
            const digitos = telefonoInput.value.replace(/\D/g, '');
            const pista = pos.querySelector('[data-cliente-frecuente]');
            if (digitos.length < 7) { pista.hidden = true; return; }
            buscandoCliente = setTimeout(() => buscarCliente(digitos, pista), 450);
        });
    }
    async function buscarCliente(digitos, pista) {
        try {
            const r = await fetch((pos.dataset.base || '/caja') + '/cliente?telefono=' + encodeURIComponent(digitos),
                { credentials: 'same-origin', headers: { Accept: 'application/json' } });
            if (!r.ok || r.redirected) return;
            const c = await r.json();
            if (telefonoInput.value.replace(/\D/g, '') !== digitos) return;   // ya escribió otro número
            if (!c.encontrado) { pista.hidden = true; return; }
            const completados = [];
            if (c.nombre && !$('#p-cliente').value.trim()) { $('#p-cliente').value = c.nombre; completados.push('nombre'); }
            if (c.direccion && !$('#p-direccion').value.trim()) { $('#p-direccion').value = c.direccion; completados.push('dirección'); }
            const veces = Number(c.pedidos) === 1 ? '1 pedido' : c.pedidos + ' pedidos';
            const fecha = c.ultimaVez ? c.ultimaVez.split('-').reverse().slice(0, 2).join('/') : '';
            pista.textContent = 'Cliente frecuente: ' + veces + (fecha ? ', el último el ' + fecha : '') + '.'
                + (completados.length ? ' Se completó ' + completados.join(' y ') + '.' : '');
            pista.hidden = false;
            actualizarResumenCliente();
            guardar();
        } catch (_) { /* sin conexión: se escribe a mano */ }
    }

    /** Abre "Cliente y nota" y lo deja a la vista (el cuerpo del pedido tiene scroll propio). */
    function abrirDatos() {
        if (!datosCliente) return;
        datosCliente.open = true;
        let caja = datosCliente.parentElement;
        while (caja && caja !== document.body && !/(auto|scroll)/.test(getComputedStyle(caja).overflowY)) {
            caja = caja.parentElement;
        }
        if (!caja || caja === document.body) return;
        const r = datosCliente.getBoundingClientRect();
        const c = caja.getBoundingClientRect();
        if (r.top < c.top || r.bottom > c.bottom) {
            caja.scrollTop += Math.round(r.top - c.top - 6);
        }
    }

    function limpiar() {
        lineas = [];
        descuento = null;
        ['cliente', 'telefono', 'direccion', 'nota', 'recibido', 'referencia'].forEach(c => { $('#p-' + c).value = ''; });
        $('#p-delivery').value = (Number(pos.dataset.costoDelivery) || 0).toFixed(2);
        const aqui = document.querySelector('input[name="tipo"][value="AQUI"]');
        if (aqui) aqui.checked = true;
        // El medio de pago se elige en cada pedido (así no se registra efectivo por descuido)
        document.querySelectorAll('input[name="metodo"]').forEach(i => { i.checked = false; });
        const pista = pos.querySelector('[data-cliente-frecuente]');
        if (pista) pista.hidden = true;
        pos.querySelectorAll('[data-solo-delivery]').forEach(c => { c.hidden = true; });
        if (datosCliente) datosCliente.open = false;
        actualizarResumenCliente();
        panel.classList.remove('abierto');
        cambio();
    }

    // ---------- Marcar agotados ----------
    function modo(activo) {
        modoAgotados = activo;
        pos.classList.toggle('modo-agotados', activo);
        pos.querySelector('[data-aviso-modo]').hidden = !activo;
        pos.querySelector('[data-solo-agotados]').hidden = !activo;
        pos.querySelectorAll('.cabecera-pagina [data-modo-agotados]').forEach(b => { b.hidden = activo; });
        const barra = pos.querySelector('[data-barra-carta]');
        if (barra) barra.hidden = activo;
        if (activo) {
            if (buscador) buscador.value = '';
            categoriaCarta = 'TODO';
            filtrosCarta.forEach((b, i) => b.classList.toggle('activo', i === 0));
        }
        aplicarFiltroCarta();
    }
    pos.addEventListener('click', e => {
        if (e.target.closest('[data-modo-agotados]')) modo(!modoAgotados);
    });

    async function cambiarAgotado(b) {
        try {
            const r = await enviar('/caja/producto/' + b.dataset.id + '/disponible');
            b.dataset.disponible = String(r.disponible);
            b.classList.toggle('agotado', !r.disponible);
            const tag = b.querySelector('[data-tag-agotado]');
            if (tag) tag.hidden = r.disponible;
            hoja.querySelectorAll('input[value="' + b.dataset.id + '"]').forEach(i => {
                if (i.name === 'salsa' || i.name === 'adicional') i.disabled = !r.disponible;
            });
            aviso(r.nombre + (r.disponible ? ' vuelve a estar disponible.' : ' marcado como agotado.'));
        } catch (err) {
            aviso(err.message, 'error');
        }
    }

    // ---------- Guardar el pedido en curso (por si se recarga la página) ----------
    function guardar() {
        try {
            const datos = { lineas: lineas, tipo: tipoPedido(), descuento: descuento };
            pos.querySelectorAll('[data-dato]').forEach(i => { datos[i.dataset.dato] = i.value; });
            sessionStorage.setItem(GUARDADO, JSON.stringify(datos));
        } catch (e) { /* sin almacenamiento: no pasa nada */ }
    }

    function recuperar() {
        let datos = null;
        try { datos = JSON.parse(sessionStorage.getItem(GUARDADO) || 'null'); } catch (e) { datos = null; }
        if (!datos || !Array.isArray(datos.lineas)) return;
        let quitadas = 0;
        lineas = datos.lineas.filter(l => {
            const b = botonProducto(l.id);
            const vale = b && (b.dataset.disponible === 'true' || b.dataset.tipo === 'BEBIDA') && Array.isArray(l.adicionales) && Array.isArray(l.salsas) && Array.isArray(l.sin);
            if (!vale) quitadas++;
            return vale;
        });
        const tipo = document.querySelector('input[name="tipo"][value="' + datos.tipo + '"]');
        if (tipo) tipo.checked = true;
        if (pos.dataset.puedeDescontar === 'true' && datos.descuento && datos.descuento.tipo && datos.descuento.motivo) {
            descuento = datos.descuento;
        }
        pos.querySelectorAll('[data-dato]').forEach(i => {
            if (typeof datos[i.dataset.dato] === 'string') i.value = datos[i.dataset.dato];
        });
        pos.querySelectorAll('[data-solo-delivery]').forEach(c => { c.hidden = tipoPedido() !== 'DELIVERY'; });
        // Si se estaba a media escritura, el bloque vuelve abierto
        const conDatos = ['cliente', 'telefono', 'direccion', 'nota'].some(c => ($('#p-' + c) || {}).value);
        if (conDatos || tipoPedido() === 'DELIVERY') abrirDatos();
        actualizarResumenCliente();
        if (quitadas > 0) aviso('Se quitó del pedido lo que ya no está disponible.', 'error');
    }

    // ---------- Avisos de la cocina: pedido listo ----------
    if (typeof escucharCambios === 'function') {
        escucharCambios([pos.dataset.base === '/mozo' ? '/user/queue/pedidos' : '/topic/pedidos', '/topic/carta'], (canal, mensaje) => {
            if (canal === '/topic/carta') { actualizarStock(); return; }
            const partes = String(mensaje).split(':');
            if (partes[0] === 'LISTO') {
                aviso('¡Pedido #' + partes[2] + ' listo para entregar!');
                if (typeof sonarListo === 'function') sonarListo();
            }
        });
    }

    document.addEventListener('actualizar', actualizarStock);   // al reconectar el tiempo real
    setInterval(actualizarStock, 30000);
    window.addEventListener('online', actualizarStock);
    document.addEventListener('visibilitychange', actualizarStock);
    actualizarStock();
    recuperar();
    aplicarFiltroCarta();
    cambio();
})();
