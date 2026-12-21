/* Correcciones por línea: vista previa orientativa y recálculo obligatorio en el servidor. */
(function () {
    'use strict';
    const editor = document.querySelector('.editor-pedido');
    if (!editor) return;
    const formularios = [...editor.querySelectorAll('[data-editar-pedido]')];
    const centavos = n => Math.round(Number(n || 0) * 100);
    const totalActual = centavos(editor.dataset.total);
    const cobrado = centavos(editor.dataset.pagado);
    let modificado = false, enviando = false;
    const formulariosModificados = new Set();
    try {
        const avisoGuardado = sessionStorage.getItem('durako-edicion-guardada');
        if (avisoGuardado) { aviso(avisoGuardado); sessionStorage.removeItem('durako-edicion-guardada'); }
    } catch (_) { /* El editor funciona también sin almacenamiento. */ }

    for (const f of formularios) {
        const sumaExtras = () => [...f.querySelectorAll('[name="extra"]:checked')].reduce((s, e) => s + centavos(e.dataset.precio), 0);
        const baseOriginal = centavos(f.dataset.unitario) - sumaExtras();
        const seleccion = f.querySelector('select[name="producto"]');
        function precioLinea() {
            const base = seleccion ? centavos(seleccion.selectedOptions[0]?.dataset.precio) : baseOriginal;
            return (base + sumaExtras()) * Number(f.elements.cantidad.value || 0);
        }
        function impacto(retirar) {
            const nuevoTotal = totalActual - centavos(f.dataset.subtotal) + (retirar ? 0 : precioLinea());
            const saldo = Math.max(0, nuevoTotal - cobrado), devolver = Math.max(0, cobrado - nuevoTotal);
            return 'Nuevo total: ' + soles(nuevoTotal / 100) + '. ' + (devolver ? 'Quedará pendiente devolver ' + soles(devolver / 100) + '.' : saldo ? 'Faltará cobrar ' + soles(saldo / 100) + '.' : 'El pedido queda cubierto por los pagos registrados.');
        }
        function actualizar() { f.querySelector('[data-impacto]').textContent = impacto(false); }
        if (seleccion) {
            seleccion.addEventListener('change', () => {
                const shawarma = seleccion.selectedOptions[0]?.dataset.tipo === 'SHAWARMA';
                f.querySelectorAll('[data-personalizable]').forEach(b => { b.hidden = !shawarma; });
                f.querySelectorAll('[name="extra"]').forEach(c => { c.checked = false; c.disabled = !shawarma || c.dataset.agotado === 'true'; });
                const ingredientes = f.querySelector('[data-ingredientes]'); ingredientes.replaceChildren();
                const plantilla = editor.querySelector('[data-ingredientes-producto="' + seleccion.value + '"]');
                if (shawarma && plantilla) ingredientes.append(plantilla.content.cloneNode(true));
                actualizar();
            });
        }
        f.addEventListener('input', () => { modificado = true; formulariosModificados.add(f); actualizar(); });
        f.addEventListener('change', () => { modificado = true; formulariosModificados.add(f); actualizar(); });
        f.addEventListener('submit', async ev => {
            ev.preventDefault();
            if (enviando) return;
            const accion = ev.submitter?.value || (seleccion ? 'AGREGAR' : 'CAMBIAR');
            if (!f.reportValidity()) return;
            const retirar = accion === 'QUITAR';
            const otros = [...formulariosModificados].some(otro => otro !== f) ? ' Los cambios sin guardar de otras líneas no se aplicarán.' : '';
            const ok = await confirmar(impacto(retirar) + otros + ' Cocina recibirá el cambio. Motivo: ' + f.elements.motivo.value.trim(), retirar ? 'Retirar línea' : 'Guardar cambio', retirar, 'Confirmar corrección');
            if (!ok || enviando) return;
            enviando = true;
            formularios.forEach(form => form.querySelectorAll('button[type="submit"]').forEach(b => { b.disabled = true; }));
            const datos = new URLSearchParams(new FormData(f)); datos.set('accion', accion);
            datos.set('adicionales', [...f.querySelectorAll('[name="extra"][data-tipo="ADICIONAL"]:checked')].map(c => c.value).join(','));
            datos.set('salsas', [...f.querySelectorAll('[name="extra"][data-tipo="SALSA"]:checked')].map(c => c.value).join(','));
            datos.set('sin', [...f.querySelectorAll('[name="sinIngrediente"]:checked')].map(c => c.value).join('|'));
            datos.delete('extra'); datos.delete('sinIngrediente');
            try {
                const r = await enviar(f.action, datos);
                const mensaje = 'Cambio guardado y enviado a cocina. Total ' + soles(r.total) + (Number(r.devolver) > 0 ? '. Pendiente devolver ' + soles(r.devolver) : Number(r.saldo) > 0 ? '. Falta cobrar ' + soles(r.saldo) : '. Cuenta cubierta.');
                try { sessionStorage.setItem('durako-edicion-guardada', mensaje); } catch (_) { aviso(mensaje); }
                modificado = false; location.reload();
            } catch (err) {
                aviso(err.message, 'error');
                enviando = false;
                formularios.forEach(form => form.querySelectorAll('button[type="submit"]').forEach(b => { b.disabled = false; }));
                // La última línea se retira anulando el pedido completo.
                if (formularios.length === 2) editor.querySelector('[value="QUITAR"]').disabled = true;
            }
        });
        actualizar();
    }
    window.addEventListener('beforeunload', e => { if (modificado && !enviando) { e.preventDefault(); e.returnValue = ''; } });
    if (typeof escucharCambios === 'function') escucharCambios(['/topic/pedidos'], (_, mensaje) => {
        if (!enviando && String(mensaje).split(':')[1] === editor.dataset.id) aviso('El pedido se actualizó en otra pantalla. Recarga para ver la información vigente.', 'error');
    });
})();
