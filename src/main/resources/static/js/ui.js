/* HotelGo Taxi — comportamiento visual compartido (no toca la lógica de negocio de app.js) */
(function () {
    // Fecha en el encabezado del panel
    document.querySelectorAll('[data-today]').forEach(function (el) {
        var f = new Date().toLocaleDateString('es-PE', { weekday: 'long', day: 'numeric', month: 'long' });
        el.textContent = f.charAt(0).toUpperCase() + f.slice(1);
    });

    // Resplandor dorado que sigue al cursor en tarjetas de estadísticas
    document.addEventListener('pointermove', function (e) {
        var card = e.target.closest && e.target.closest('.stat-card');
        if (!card) return;
        var r = card.getBoundingClientRect();
        card.style.setProperty('--mx', (e.clientX - r.left) + 'px');
        card.style.setProperty('--my', (e.clientY - r.top) + 'px');
    });

    // Aparición al hacer scroll
    var items = document.querySelectorAll('.reveal');
    if ('IntersectionObserver' in window && items.length) {
        var io = new IntersectionObserver(function (entries) {
            entries.forEach(function (en) {
                if (en.isIntersecting) { en.target.classList.add('in'); io.unobserve(en.target); }
            });
        }, { threshold: 0.12 });
        items.forEach(function (el) { io.observe(el); });
    } else {
        items.forEach(function (el) { el.classList.add('in'); });
    }

    // Mostrar / ocultar contraseña
    document.querySelectorAll('[data-toggle-pw]').forEach(function (btn) {
        btn.addEventListener('click', function () {
            var input = document.getElementById(btn.dataset.togglePw);
            if (!input) return;
            input.type = input.type === 'password' ? 'text' : 'password';
            btn.setAttribute('aria-pressed', input.type === 'text');
        });
    });
})();
