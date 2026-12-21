/* =====================================================
   Shawarma Durako · tiempo real (WebSocket/STOMP)
   y recarga solo la parte de la página que cambió.
   ===================================================== */

/**
 * Se conecta al servidor y escucha los canales indicados.
 * @param {string[]} canales  ej. ['/topic/cocina']
 * @param {function(string, string)} alRecibir  (canal, mensaje)
 */
function escucharCambios(canales, alRecibir) {
    if (typeof StompJs === 'undefined') {
        console.warn('Sin librería STOMP (¿sin internet?). Se usará solo el refresco periódico.');
        return;
    }
    const protocolo = location.protocol === 'https:' ? 'wss://' : 'ws://';
    const cliente = new StompJs.Client({
        brokerURL: protocolo + location.host + '/ws',
        reconnectDelay: 3000   // si se corta, reintenta cada 3 s
    });
    let yaConectado = false;
    cliente.onConnect = () => {
        marcarConexion(true);
        canales.forEach(canal => cliente.subscribe(canal, msg => alRecibir(canal, msg.body)));
        // Al volver la conexión se refresca al toque: los avisos de mientras tanto se perdieron
        if (yaConectado) document.dispatchEvent(new CustomEvent('actualizar', { detail: { reconexion: true } }));
        yaConectado = true;
    };
    cliente.onWebSocketClose = () => marcarConexion(false);
    cliente.activate();
}

/**
 * Pide al servidor un pedazo de HTML y lo pone dentro del contenedor.
 * Si la sesión expiró, recarga la página completa (irá al login).
 */
const refrescos = new Map();
function refrescar(selector, url) {
    const activo = refrescos.get(selector);
    if (activo) { activo.repetir = true; return activo.promesa; }
    const estado = { repetir: false, promesa: null };
    estado.promesa = actualizarFragmento(selector, url).finally(() => {
        refrescos.delete(selector);
        if (estado.repetir) return refrescar(selector, url);
    });
    refrescos.set(selector, estado);
    return estado.promesa;
}
function actualizarFragmento(selector, url) {
    const contenedor = document.querySelector(selector);
    if (!contenedor) return Promise.resolve();
    return fetch(url, { credentials: 'same-origin' })
        .then(r => {
            // Sesión vencida: la página completa irá al login. Un error del servidor no recarga (evita bucles).
            if (r.redirected || r.status === 401 || r.status === 403) { location.reload(); return null; }
            if (!r.ok) return null;
            return r.text();
        })
        .then(html => {
            if (html === null) return;
            // Lo que ya estaba en pantalla, para resaltar solo lo nuevo o lo que cambió
            const antes = new Set([...contenedor.querySelectorAll('[data-clave]')].map(e => e.dataset.clave));
            const historialAbierto = contenedor.querySelector('[data-historial]')?.open;
            contenedor.innerHTML = html;
            const historial = contenedor.querySelector('[data-historial]');
            if (historial && historialAbierto) historial.open = true;
            if (antes.size) {
                contenedor.querySelectorAll('[data-clave]').forEach(e => {
                    if (!antes.has(e.dataset.clave)) e.classList.add('recien');
                });
            }
            if (window.mejorar) window.mejorar(contenedor);
        })
        .catch(() => { /* sin conexión: se intentará en el próximo aviso */ });
}

/** Refresco de respaldo cada cierto tiempo, por si se pierde algún aviso. */
function refrescarCada(segundos, selector, url) {
    const actualizarVisible = () => { if (!document.hidden) refrescar(selector, url); };
    setInterval(actualizarVisible, segundos * 1000);
    document.addEventListener('visibilitychange', actualizarVisible);
    window.addEventListener('online', actualizarVisible);
}

/**
 * Aviso de sonido FUERTE para la cocina (y para el mozo cuando hay platos listos):
 * una campanita de mostrador: tin, tin, tin, tin (dos veces), que se escucha aunque haya bulla.
 * Los navegadores solo permiten sonido después de tocar la pantalla una vez.
 */
let audioCtx = null;
let salidaAudio = null;
function prepararAudio() {
    if (!audioCtx && (window.AudioContext || window.webkitAudioContext)) {
        audioCtx = new (window.AudioContext || window.webkitAudioContext)();
        // Compresor + volumen alto: suena fuerte sin distorsionar
        const compresor = audioCtx.createDynamicsCompressor();
        compresor.threshold.value = -18;
        compresor.knee.value = 6;
        compresor.ratio.value = 8;
        compresor.attack.value = 0.002;
        compresor.release.value = 0.15;
        salidaAudio = audioCtx.createGain();
        salidaAudio.gain.value = 1.0;
        salidaAudio.connect(compresor).connect(audioCtx.destination);
    }
    if (audioCtx && audioCtx.state === 'suspended') audioCtx.resume();
}
document.addEventListener('click', prepararAudio);
document.addEventListener('touchstart', prepararAudio, { passive: true });

/**
 * Un "tin" de campana de mostrador: tono agudo con los armónicos de una campana
 * de metal (no son múltiplos exactos, por eso suena a campana y no a pitido).
 */
function tin(ctx, destino, frecuencia, inicio, volumen) {
    // [multiplicador, peso, duración]: el tono principal dura más, los agudos se apagan rápido
    [[1, 1, 1.4], [2.76, 0.45, 0.7], [5.40, 0.22, 0.4], [8.93, 0.1, 0.25]].forEach(([mult, peso, dura]) => {
        const osc = ctx.createOscillator();
        const vol = ctx.createGain();
        osc.type = 'sine';
        osc.frequency.setValueAtTime(frecuencia * mult, inicio);
        vol.gain.setValueAtTime(0.0001, inicio);
        vol.gain.exponentialRampToValueAtTime(volumen * peso, inicio + 0.004);
        vol.gain.exponentialRampToValueAtTime(0.0001, inicio + dura);
        osc.connect(vol).connect(destino);
        osc.start(inicio);
        osc.stop(inicio + dura + 0.05);
    });
}

/** Campana de pedido nuevo: tin, tin, tin, tin… y otra vez, para que se oiga aunque haya bulla. */
function campanaTinTin(ctx, destino, t) {
    [0, 0.3, 0.6, 0.9, 1.6, 1.9, 2.2, 2.5].forEach(d => tin(ctx, destino, 1760, t + d, 0.9));
}

function sonarAviso() {
    prepararAudio();
    if (!audioCtx) return;
    campanaTinTin(audioCtx, salidaAudio, audioCtx.currentTime + 0.02);
    if (navigator.vibrate) navigator.vibrate([120, 180, 120, 180, 120, 180, 120]);
}

/**
 * Aviso de DEMORA (un pedido pasó a rojo): distinto a la campana de pedido nuevo,
 * son tres pitidos graves que bajan, como "¡ojo, ojo, ojo!".
 */
function sonarDemora() {
    prepararAudio();
    if (!audioCtx) return;
    const t = audioCtx.currentTime + 0.02;
    [[784, 0], [659, 0.28], [523, 0.56]].forEach(([f, d]) => {
        const osc = audioCtx.createOscillator();
        const vol = audioCtx.createGain();
        osc.type = 'square';
        osc.frequency.setValueAtTime(f, t + d);
        vol.gain.setValueAtTime(0.0001, t + d);
        vol.gain.exponentialRampToValueAtTime(0.35, t + d + 0.015);
        vol.gain.setValueAtTime(0.35, t + d + 0.16);
        vol.gain.exponentialRampToValueAtTime(0.0001, t + d + 0.22);
        osc.connect(vol).connect(salidaAudio);
        osc.start(t + d);
        osc.stop(t + d + 0.25);
    });
    if (navigator.vibrate) navigator.vibrate([150, 80, 150, 80, 150]);
}

/** El sonido ya está permitido (el navegador lo habilita después de tocar la pantalla). */
function sonidoActivo() {
    return !!audioCtx && audioCtx.state === 'running';
}

/**
 * Mantiene la pantalla encendida (tablet de cocina). El navegador suelta el bloqueo al
 * cambiar de pestaña, así que se vuelve a pedir cada vez que la pantalla vuelve a verse.
 */
let bloqueoPantalla = null;
async function mantenerPantallaEncendida() {
    if (!('wakeLock' in navigator)) return false;
    const pedir = async () => {
        if (document.visibilityState !== 'visible' || (bloqueoPantalla && !bloqueoPantalla.released)) return;
        try { bloqueoPantalla = await navigator.wakeLock.request('screen'); } catch (_) { /* sin permiso: no pasa nada */ }
    };
    document.addEventListener('visibilitychange', pedir);
    await pedir();
    return true;
}

/** Indicador "En vivo" (verde) o "Reconectando" (gris). */
function marcarConexion(conectado) {
    const indicador = document.getElementById('en-vivo');
    if (!indicador) return;
    indicador.classList.toggle('conectado', conectado);
    indicador.textContent = conectado ? 'En vivo' : 'Reconectando…';
    indicador.title = conectado
        ? 'Los cambios aparecen al instante'
        : 'Sin conexión en vivo: la pantalla se actualiza cada minuto';
}

/** Aviso corto para la caja: tin-tin (un pedido está listo para entregar). */
function sonarListo() {
    prepararAudio();
    if (!audioCtx) return;
    const t = audioCtx.currentTime + 0.02;
    [0, 0.28].forEach(d => tin(audioCtx, salidaAudio, 1568, t + d, 0.8));
    if (navigator.vibrate) navigator.vibrate([100, 120, 100]);
}
