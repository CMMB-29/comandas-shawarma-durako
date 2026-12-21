/* Conteos y reposiciones auditadas, con protección ante reintentos. */
(function () {
    'use strict';
    document.addEventListener('submit', async ev => {
        const f = ev.target.closest('[data-gestionar-stock]');
        if (!f) return;
        ev.preventDefault();
        if (f.dataset.enviando || !f.reportValidity()) return;
        const accion = f.elements.accion.value;
        const unidades = Number(f.elements.cantidad.value);
        if (accion === 'REPONER' && unidades < 1) { aviso('La reposición debe ser mayor a cero.', 'error'); return; }
        if (f.dataset.enviando) return;
        f.dataset.enviando = '1'; const b = f.querySelector('button[type="submit"]'); b.disabled = true;
        try { await enviar(f.action, new URLSearchParams(new FormData(f))); location.reload(); }
        catch (err) { aviso(err.message, 'error'); delete f.dataset.enviando; b.disabled = false; }
    });
})();
