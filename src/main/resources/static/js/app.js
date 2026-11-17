const app = {
    drivers: [],

    escapeHtml(str) {
        if (str === null || str === undefined) return '';
        return String(str)
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;')
            .replace(/'/g, '&#39;');
    },

    avatarHtml(d) {
        const nombres = (d && d.nombres) || '';
        const apellidos = (d && d.apellidos) || '';
        const iniciales = ((nombres[0] || '') + (apellidos[0] || '')).toUpperCase() || 'TX';
        if (d && d.fotoUrl) {
            const url = this.escapeHtml(d.fotoUrl);
            return `<img src="${url}" alt="Avatar" class="avatar" onerror="this.style.display='none'; if(this.nextElementSibling) this.nextElementSibling.style.display='inline-flex';"><span class="avatar-initials" style="display:none;">${iniciales}</span>`;
        }
        return `<span class="avatar-initials">${iniciales}</span>`;
    },

    formatearFechaRegistro(fecha) {
        if (!fecha) return '—';
        if (typeof fecha === 'string') return fecha.split('T')[0];
        if (Array.isArray(fecha)) {
            return `${fecha[0]}-${String(fecha[1]).padStart(2, '0')}-${String(fecha[2]).padStart(2, '0')}`;
        }
        try {
            return new Date(fecha).toISOString().split('T')[0];
        } catch (e) {
            return String(fecha);
        }
    },

    formatearDocumento(tipo, numero) {
        const e = t => this.escapeHtml(t);
        if (!tipo && !numero) return '<span class="muted">—</span>';
        let tipoLabel = (tipo || 'DOC').toUpperCase();
        if (tipoLabel === 'CARNET_EXTRANJERIA') tipoLabel = 'C. Extranjería';
        else if (tipoLabel === 'PASAPORTE') tipoLabel = 'Pasaporte';
        else if (tipoLabel === 'DNI') tipoLabel = 'DNI';

        return `
            <div class="doc-cell">
                <span class="doc-pill">${e(tipoLabel)}</span>
                <span class="doc-number">${e(numero || '—')}</span>
            </div>
        `;
    },

    pagination: {
        conductores: { page: 1, pageSize: 8 },
        aprobaciones: { page: 1, pageSize: 8 },
        viajes: { page: 1, pageSize: 8 }
    },

    onSearchInput(modulo) {
        if (this.pagination[modulo]) this.pagination[modulo].page = 1;
        if (modulo === 'conductores') this.renderConductoresTable();
        else if (modulo === 'aprobaciones') this.renderAprobacionesTable();
        else if (modulo === 'viajes') this.renderViajesTable();
    },

    cambiarPagina(modulo, nuevaPagina) {
        if (!this.pagination[modulo]) return;
        this.pagination[modulo].page = Math.max(1, nuevaPagina);
        if (modulo === 'conductores') this.renderConductoresTable();
        else if (modulo === 'aprobaciones') this.renderAprobacionesTable();
        else if (modulo === 'viajes') this.renderViajesTable();
    },

    cambiarPageSize(modulo, nuevoSize) {
        if (!this.pagination[modulo]) return;
        this.pagination[modulo].pageSize = parseInt(nuevoSize, 10) || 8;
        this.pagination[modulo].page = 1;
        if (modulo === 'conductores') this.renderConductoresTable();
        else if (modulo === 'aprobaciones') this.renderAprobacionesTable();
        else if (modulo === 'viajes') this.renderViajesTable();
    },

    ejecutarAccion(selectEl) {
        if (!selectEl) return;
        const val = selectEl.value;
        selectEl.selectedIndex = 0;
        if (!val) return;

        const partes = val.split(':');
        const comando = partes[0];
        const id = Number(partes[1]);

        if (comando === 'evaluar') {
            this.evaluarConductor(id);
        } else if (comando === 'estado') {
            const nuevoEstado = partes[2];
            this.pedirCambioEstado(null, id, nuevoEstado);
        } else if (comando === 'editar') {
            this.editarConductor(null, id);
        }
    },

    renderPaginationControls(modulo, totalItems, countElId, controlsElId, labelSingular, labelPlural) {
        const pag = this.pagination[modulo] || { page: 1, pageSize: 8 };
        const totalPages = Math.max(1, Math.ceil(totalItems / pag.pageSize));
        if (pag.page > totalPages) pag.page = totalPages;
        const page = pag.page;
        const pageSize = pag.pageSize;

        const startItem = totalItems === 0 ? 0 : (page - 1) * pageSize + 1;
        const endItem = Math.min(page * pageSize, totalItems);

        const countEl = document.getElementById(countElId);
        if (countEl) {
            if (totalItems === 0) {
                countEl.textContent = `0 ${labelPlural}`;
            } else {
                countEl.innerHTML = `Mostrando <b>${startItem}</b> &ndash; <b>${endItem}</b> de <b>${totalItems}</b> ${totalItems === 1 ? labelSingular : labelPlural}`;
            }
        }

        const controlsEl = document.getElementById(controlsElId);
        if (!controlsEl) return;

        if (totalItems === 0) {
            controlsEl.innerHTML = '';
            return;
        }

        let buttonsHtml = '';

        const prevDisabled = page <= 1 ? 'disabled' : '';
        buttonsHtml += `<button type="button" class="page-btn nav-btn" ${prevDisabled} onclick="app.cambiarPagina('${modulo}', ${page - 1})" title="Página anterior">&lsaquo; Anterior</button>`;

        let pages = [];
        if (totalPages <= 7) {
            for (let i = 1; i <= totalPages; i++) pages.push(i);
        } else {
            if (page <= 4) {
                pages = [1, 2, 3, 4, 5, '...', totalPages];
            } else if (page >= totalPages - 3) {
                pages = [1, '...', totalPages - 4, totalPages - 3, totalPages - 2, totalPages - 1, totalPages];
            } else {
                pages = [1, '...', page - 1, page, page + 1, '...', totalPages];
            }
        }

        pages.forEach(p => {
            if (p === '...') {
                buttonsHtml += `<span class="page-dots">&hellip;</span>`;
            } else {
                const isActive = p === page ? 'active' : '';
                buttonsHtml += `<button type="button" class="page-btn ${isActive}" onclick="app.cambiarPagina('${modulo}', ${p})">${p}</button>`;
            }
        });

        const nextDisabled = page >= totalPages ? 'disabled' : '';
        buttonsHtml += `<button type="button" class="page-btn nav-btn" ${nextDisabled} onclick="app.cambiarPagina('${modulo}', ${page + 1})" title="Página siguiente">Siguiente &rsaquo;</button>`;

        const sizeSelect = `
            <div class="pagination-size">
                <label for="${modulo}-page-size">Por pág:</label>
                <select id="${modulo}-page-size" onchange="app.cambiarPageSize('${modulo}', this.value)">
                    <option value="5" ${pageSize === 5 ? 'selected' : ''}>5</option>
                    <option value="8" ${pageSize === 8 ? 'selected' : ''}>8</option>
                    <option value="15" ${pageSize === 15 ? 'selected' : ''}>15</option>
                    <option value="25" ${pageSize === 25 ? 'selected' : ''}>25</option>
                </select>
            </div>
        `;

        controlsEl.innerHTML = buttonsHtml + sizeSelect;
    },

    init() {
        if (document.getElementById('dashboard-content')) {
            this.loadDashboardData();
        } else if (document.getElementById('aprobaciones-content')) {
            this.loadAprobacionesData();
        } else if (document.getElementById('conductores-content')) {
            this.loadConductoresData();
        } else if (document.getElementById('viajes-content')) {
            this.loadViajesData();
        } else if (document.getElementById('configuracion-content')) {
            this.loadConfiguracionData();
        }
        this.syncSidebarPendientes();
    },

    async loadDashboardData() {
        if (!document.getElementById('dashboard-content')) return;
        const setText = (id, v) => { const el = document.getElementById(id); if (el) el.textContent = v; };
        const e = t => this.escapeHtml(t);
        try {
            const [rT, rV] = await Promise.all([fetch('/api/taxistas'), fetch('/api/viajes')]);
            if (!rT.ok || !rV.ok) throw new Error('HTTP');
            const taxistas = await rT.json();
            const viajes = await rV.json();

            const habilitados = taxistas.filter(t => t.estado === 'HABILITADO').length;
            const pendientes = taxistas.filter(t => t.estado === 'PENDIENTE').length;
            setText('dash-conductores', `${habilitados} / ${taxistas.length}`);
            setText('dash-conductores-desc', pendientes > 0
                ? `${pendientes} pendiente${pendientes === 1 ? '' : 's'} de aprobación` : 'Sin solicitudes pendientes');

            const hoy = new Date().toDateString();
            const deHoy = viajes.filter(v => new Date(v.fechaSolicitud).toDateString() === hoy);
            setText('dash-viajes-hoy', deHoy.length);
            setText('dash-viajes-hoy-desc', `${deHoy.filter(v => v.estado === 'FINALIZADO').length} finalizados hoy`);
            setText('dash-solicitados', viajes.filter(v => v.estado === 'SOLICITADO').length);
            const enCurso = viajes.filter(v => this.EN_CURSO.includes(v.estado));
            setText('dash-en-curso', enCurso.length);

            const nombreConductor = v => v.conductor
                ? `${e(v.conductor.nombres)} ${e(v.conductor.apellidos)}` : '<span class="muted">Sin asignar</span>';
            const etiqueta = v => this.ESTADOS_VIAJE[v.estado] || { texto: v.estado, clase: '' };

            const enCursoBody = document.getElementById('en-curso-tbody');
            if (enCursoBody) {
                enCursoBody.innerHTML = enCurso.length === 0
                    ? '<tr><td colspan="4" class="empty-row">No hay servicios en curso.</td></tr>'
                    : enCurso.map(v => `
                        <tr>
                            <td><b>${nombreConductor(v)}</b></td>
                            <td>${e(v.pasajero)}</td>
                            <td><span class="badge ${etiqueta(v).clase}">${etiqueta(v).texto}</span></td>
                            <td>${v.ubicacion
                                ? `<a class="action-link" target="_blank" rel="noopener" href="https://www.google.com/maps/search/?api=1&query=${v.ubicacion.latitud},${v.ubicacion.longitud}">Ver en mapa</a>`
                                : '<span class="muted">—</span>'}</td>
                        </tr>`).join('');
            }

            const recientesBody = document.getElementById('recent-viajes-tbody');
            if (recientesBody) {
                const recientes = viajes.slice(0, 6);
                recientesBody.innerHTML = recientes.length === 0
                    ? '<tr><td colspan="3" class="empty-row">Aún no hay servicios solicitados.</td></tr>'
                    : recientes.map(v => `
                        <tr>
                            <td>
                                <div style="font-weight: 600;">${nombreConductor(v)}</div>
                                <div style="font-size: 11px; color: var(--text-secondary);">${e(v.pasajero)}</div>
                            </td>
                            <td>${e(v.hotelNombre)} → ${e(v.aeropuerto)}</td>
                            <td><span class="badge ${etiqueta(v).clase}">${etiqueta(v).texto}</span></td>
                        </tr>`).join('');
            }
        } catch (err) {
            console.error(err);
            ['en-curso-tbody', 'recent-viajes-tbody'].forEach(id => {
                const el = document.getElementById(id);
                if (el) el.innerHTML = '<tr><td colspan="4" class="empty-row">No se pudieron cargar los datos.</td></tr>';
            });
        }
    },

    // ═══════════════ Conductores y Módulo de Aprobación ═══════════════
    drivers: [],
    filtroEstado: 'TODOS',
    cambioPendiente: null,

    ACCIONES_ESTADO: {
        PENDIENTE: [
            { estado: 'HABILITADO', texto: 'Aprobar', clase: 'success' },
            { estado: 'DESHABILITADO', texto: 'Rechazar', clase: 'danger' }
        ],
        HABILITADO: [
            { estado: 'DESHABILITADO', texto: 'Deshabilitar', clase: 'danger' }
        ],
        DESHABILITADO: [
            { estado: 'HABILITADO', texto: 'Habilitar', clase: 'success' }
        ]
    },

    ETIQUETAS_ESTADO: {
        PENDIENTE: { texto: 'Pendiente de aprobación', clase: 'inactive' },
        HABILITADO: { texto: 'Habilitado', clase: 'active' },
        DESHABILITADO: { texto: 'Deshabilitado', clase: 'suspended' }
    },

    async syncSidebarPendientes() {
        const badge = document.getElementById('sidebar-pendientes-count');
        if (!badge) return;
        try {
            if (!this.drivers || this.drivers.length === 0) {
                const res = await fetch('/api/taxistas');
                if (res.ok) this.drivers = await res.json();
            }
            const pendientes = (this.drivers || []).filter(d => d.estado === 'PENDIENTE').length;
            this.actualizarBadgeSidebar(pendientes);
        } catch (e) {
            // ignore
        }
    },

    actualizarBadgeSidebar(pendientes) {
        const badge = document.getElementById('sidebar-pendientes-count');
        if (!badge) return;
        if (pendientes > 0) {
            badge.textContent = pendientes;
            badge.style.display = 'inline-block';
        } else {
            badge.style.display = 'none';
        }
    },

    // ═══════════════ Subsección 1: Aprobaciones (Datos que llegan de registro) ═══════════════
    filtroEstadoAprobaciones: 'PENDIENTE',

    setFiltroEstadoAprobaciones(pill) {
        document.querySelectorAll('#filtro-estado-aprobaciones .pill').forEach(p => p.classList.remove('active'));
        pill.classList.add('active');
        this.filtroEstadoAprobaciones = pill.dataset.estado;
        this.pagination.aprobaciones.page = 1;
        this.renderAprobacionesTable();
    },

    async loadAprobacionesData() {
        const tbody = document.getElementById('aprobaciones-tbody');
        if (!tbody) return;
        try {
            const response = await fetch('/api/taxistas');
            if (!response.ok) throw new Error('HTTP ' + response.status);
            this.drivers = await response.json();
        } catch (e) {
            console.error(e);
            this.drivers = [];
            tbody.innerHTML = '<tr><td colspan="6" class="empty-row">No se pudo cargar la lista de solicitudes. ¿Está corriendo la API?</td></tr>';
            return;
        }
        const pendientes = (this.drivers || []).filter(d => (d.estado || '').toUpperCase() === 'PENDIENTE').length;
        this.actualizarBadgeSidebar(pendientes);
        this.renderAprobacionesTable();
    },

    renderAprobacionesTable() {
        const tbody = document.getElementById('aprobaciones-tbody');
        if (!tbody) return;

        const busqueda = (document.getElementById('buscar-aprobacion')?.value || '').trim().toLowerCase();
        const todosDrivers = this.drivers || [];

        // En la tabla Aprobaciones SOLO deben estar los nuevos taxistas esperando aprobación (PENDIENTE)
        const pendientes = todosDrivers.filter(d => (d.estado || '').toUpperCase() === 'PENDIENTE');

        const visibles = pendientes.filter(d => {
            const doc = d.numeroDocumento || '';
            const texto = `${d.nombres || ''} ${d.apellidos || ''} ${d.placaAuto || ''} ${doc} ${d.correoElectronico || ''}`.toLowerCase();
            return !busqueda || texto.includes(busqueda);
        });

        if (visibles.length === 0) {
            const mensaje = busqueda
                ? 'Ninguna solicitud pendiente coincide con la búsqueda.'
                : '✓ No hay solicitudes de nuevos taxistas pendientes de aprobación en este momento.';
            tbody.innerHTML = `<tr><td colspan="6" class="empty-row">${mensaje}</td></tr>`;
        } else {
            const pag = this.pagination.aprobaciones;
            const totalPages = Math.max(1, Math.ceil(visibles.length / pag.pageSize));
            if (pag.page > totalPages) pag.page = totalPages;
            const inicio = (pag.page - 1) * pag.pageSize;
            const paginaItems = visibles.slice(inicio, inicio + pag.pageSize);

            tbody.innerHTML = paginaItems.map(d => {
                const fechaReg = this.formatearFechaRegistro(d.fechaRegistro);
                const docHtml = this.formatearDocumento(d.tipoDocumento, d.numeroDocumento);
                const etiqueta = this.ETIQUETAS_ESTADO[d.estado] || { texto: 'Pendiente de aprobación', clase: 'inactive' };

                const acciones = `
                    <select class="action-select" onchange="app.ejecutarAccion(this)">
                        <option value="" disabled selected>Acciones ▾</option>
                        <option value="evaluar:${d.id}">📋 Evaluar Expediente</option>
                        <option value="estado:${d.id}:HABILITADO">✓ Aprobar Solicitud</option>
                        <option value="estado:${d.id}:DESHABILITADO">✕ Rechazar Solicitud</option>
                    </select>
                `;

                return `
                    <tr>
                        <td>
                            <div class="driver-info">
                                ${this.avatarHtml(d)}
                                <div>
                                    <div style="font-weight: 700; color: var(--text-primary);">${this.escapeHtml(d.nombres)} ${this.escapeHtml(d.apellidos)}</div>
                                    <div style="font-size: 11.5px; color: var(--text-secondary); margin-top: 2px;">${this.escapeHtml(d.telefono || '—')}</div>
                                </div>
                            </div>
                        </td>
                        <td>${docHtml}</td>
                        <td>
                            <span class="placa-badge">${this.escapeHtml(d.placaAuto || '—')}</span>
                        </td>
                        <td><span style="color: var(--text-secondary); font-size: 12.5px; font-variant-numeric: tabular-nums;">${fechaReg}</span></td>
                        <td><span class="badge ${etiqueta.clase}">${etiqueta.texto}</span></td>
                        <td class="text-right">
                            <div class="table-actions">
                                ${acciones}
                            </div>
                        </td>
                    </tr>`;
            }).join('');
        }

        this.renderPaginationControls('aprobaciones', visibles.length, 'aprobaciones-count', 'aprobaciones-pagination-controls', 'solicitud pendiente', 'solicitudes pendientes');
    },

    // ═══════════════ Subsección 2: Conductores (Los que ya fueron aprobados) ═══════════════
    filtroEstadoAprobados: 'TODOS',

    setFiltroEstadoAprobados(pill) {
        document.querySelectorAll('#filtro-estado-aprobados .pill').forEach(p => p.classList.remove('active'));
        pill.classList.add('active');
        this.filtroEstadoAprobados = pill.dataset.estado;
        this.pagination.conductores.page = 1;
        this.renderConductoresTable();
    },

    async loadConductoresData() {
        const tbody = document.getElementById('conductores-tbody');
        if (!tbody) return;
        try {
            const response = await fetch('/api/taxistas');
            if (!response.ok) throw new Error('HTTP ' + response.status);
            this.drivers = await response.json();
        } catch (e) {
            console.error(e);
            this.drivers = [];
            tbody.innerHTML = '<tr><td colspan="7" class="empty-row">No se pudo cargar la lista de conductores. ¿Está corriendo la API?</td></tr>';
            return;
        }
        const pendientes = this.drivers.filter(d => d.estado === 'PENDIENTE').length;
        this.actualizarBadgeSidebar(pendientes);
        this.renderConductoresTable();
    },

    renderConductoresTable() {
        const tbody = document.getElementById('conductores-tbody');
        if (!tbody) return;

        // En la tabla Conductores SOLO deben estar los aprobados (HABILITADO o DESHABILITADO), NUNCA pendientes
        const todos = this.drivers || [];
        const aprobados = todos.filter(d => (d.estado || '').toUpperCase() !== 'PENDIENTE');

        const busqueda = (document.getElementById('buscar-conductor')?.value || '').trim().toLowerCase();
        const visibles = aprobados.filter(d => {
            const pasaEstado = this.filtroEstadoAprobados === 'TODOS' || d.estado === this.filtroEstadoAprobados;
            const doc = d.numeroDocumento || '';
            const texto = `${d.nombres} ${d.apellidos} ${d.placaAuto} ${doc}`.toLowerCase();
            return pasaEstado && (!busqueda || texto.includes(busqueda));
        });

        if (visibles.length === 0) {
            tbody.innerHTML = `<tr><td colspan="7" class="empty-row">${aprobados.length === 0
                ? 'Aún no hay conductores aprobados registrados.'
                : 'Ningún conductor coincide con el filtro.'}</td></tr>`;
        } else {
            const pag = this.pagination.conductores;
            const totalPages = Math.max(1, Math.ceil(visibles.length / pag.pageSize));
            if (pag.page > totalPages) pag.page = totalPages;
            const inicio = (pag.page - 1) * pag.pageSize;
            const paginaItems = visibles.slice(inicio, inicio + pag.pageSize);

            tbody.innerHTML = paginaItems.map(d => {
                const etiqueta = this.ETIQUETAS_ESTADO[d.estado] || { texto: d.estado, clase: '' };
                const accionCambio = d.estado === 'HABILITADO'
                    ? `<option value="estado:${d.id}:DESHABILITADO">⛔ Deshabilitar</option>`
                    : `<option value="estado:${d.id}:HABILITADO">✓ Habilitar</option>`;

                const fechaReg = this.formatearFechaRegistro(d.fechaRegistro);
                const docHtml = this.formatearDocumento(d.tipoDocumento, d.numeroDocumento);
                const ratingHtml = d.valoracionPromedio
                    ? `<span class="rating-pill"><span class="star">★</span> ${d.valoracionPromedio.toFixed(1)}</span>`
                    : `<span class="rating-pill new">Nuevo</span>`;

                return `
                    <tr>
                        <td>
                            <div class="driver-info">
                                ${this.avatarHtml(d)}
                                <div>
                                    <div style="font-weight: 700; color: var(--text-primary);">${this.escapeHtml(d.nombres)} ${this.escapeHtml(d.apellidos)}</div>
                                    <div style="font-size: 11.5px; color: var(--text-secondary); margin-top: 2px;">${this.escapeHtml(d.telefono || '—')}</div>
                                </div>
                            </div>
                        </td>
                        <td>${docHtml}</td>
                        <td>
                            <span class="placa-badge">${this.escapeHtml(d.placaAuto || '—')}</span>
                        </td>
                        <td><span class="badge ${etiqueta.clase}">${etiqueta.texto}</span></td>
                        <td class="text-center">${ratingHtml}</td>
                        <td><span style="color: var(--text-secondary); font-size: 12.5px; font-variant-numeric: tabular-nums;">${fechaReg}</span></td>
                        <td class="text-right">
                            <div class="table-actions">
                                <select class="action-select" onchange="app.ejecutarAccion(this)">
                                    <option value="" disabled selected>Acciones ▾</option>
                                    <option value="evaluar:${d.id}">📄 Ver Expediente</option>
                                    ${accionCambio}
                                    <option value="editar:${d.id}">✏️ Editar Conductor</option>
                                </select>
                            </div>
                        </td>
                    </tr>`;
            }).join('');
        }

        this.renderPaginationControls('conductores', visibles.length, 'conductores-count', 'conductores-pagination-controls', 'conductor aprobado', 'conductores aprobados');
    },

    renderDriversTable() {
        if (document.getElementById('aprobaciones-content')) {
            this.renderAprobacionesTable();
        } else if (document.getElementById('conductores-content')) {
            this.renderConductoresTable();
        }
    },

    // ═══════════════ Módulo de Evaluación de Expediente (Superadmin) ═══════════════
    evaluarConductor(id) {
        const d = this.drivers.find(x => x.id === id);
        if (!d) return;

        const bodyEl = document.getElementById('evaluacion-body');
        const footerEl = document.getElementById('evaluacion-footer');
        const etiqueta = this.ETIQUETAS_ESTADO[d.estado] || { texto: d.estado, clase: '' };

        const fotoBox = (url, alt, ancho) => url
            ? `<img src="${this.escapeHtml(url)}" alt="${alt}" style="width: 100%; height: 160px; object-fit: cover; border-radius: 8px; border: 1px solid var(--border-color);">`
            : `<div style="height: 160px; display: flex; align-items: center; justify-content: center; border-radius: 8px; border: 1px dashed var(--border-color); color: var(--text-secondary); font-size: 13px;">Sin foto</div>`;
        const fotoUser = d.fotoUrl;
        const fotoAuto = d.fotoAutoUrl;

        bodyEl.innerHTML = `
            <div style="display: flex; gap: 20px; margin-bottom: 24px;">
                <div style="flex: 1; text-align: center; background: #FAF9F6; border: 1px solid var(--border-color); border-radius: 12px; padding: 14px;">
                    <div style="font-size: 11px; font-weight: 700; color: var(--text-secondary); text-transform: uppercase; margin-bottom: 8px;">Fotografía del Conductor</div>
                    ${fotoBox(fotoUser, 'Foto Conductor')}
                </div>
                <div style="flex: 1; text-align: center; background: #FAF9F6; border: 1px solid var(--border-color); border-radius: 12px; padding: 14px;">
                    <div style="font-size: 11px; font-weight: 700; color: var(--text-secondary); text-transform: uppercase; margin-bottom: 8px;">Fotografía del Vehículo</div>
                    ${fotoBox(fotoAuto, 'Foto Auto')}
                </div>
            </div>

            <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 16px; font-size: 14px; background: #FFF; padding: 16px; border-radius: 12px; border: 1px solid var(--border-color);">
                <div>
                    <span style="color: var(--text-secondary); font-size: 12px;">Nombres y Apellidos:</span>
                    <div style="font-weight: 700; font-size: 15px;">${this.escapeHtml(d.nombres)} ${this.escapeHtml(d.apellidos)}</div>
                </div>
                <div>
                    <span style="color: var(--text-secondary); font-size: 12px;">Estado Actual:</span>
                    <div><span class="badge ${etiqueta.clase}">${etiqueta.texto}</span></div>
                </div>
                <div>
                    <span style="color: var(--text-secondary); font-size: 12px;">Documento de Identidad:</span>
                    <div style="font-weight: 600;">${d.tipoDocumento || '—'}: ${this.escapeHtml(d.numeroDocumento || '—')}</div>
                </div>
                <div>
                    <span style="color: var(--text-secondary); font-size: 12px;">Fecha de Nacimiento:</span>
                    <div style="font-weight: 600;">${d.fechaNacimiento || '—'}</div>
                </div>
                <div>
                    <span style="color: var(--text-secondary); font-size: 12px;">Correo Electrónico:</span>
                    <div style="font-weight: 600;">${this.escapeHtml(d.correoElectronico || '—')}</div>
                </div>
                <div>
                    <span style="color: var(--text-secondary); font-size: 12px;">Teléfono / Celular:</span>
                    <div style="font-weight: 600;">${this.escapeHtml(d.telefono || '—')}</div>
                </div>
                <div style="grid-column: span 2;">
                    <span style="color: var(--text-secondary); font-size: 12px;">Domicilio Registrado:</span>
                    <div style="font-weight: 600;">${this.escapeHtml(d.domicilio || '—')}</div>
                </div>
                <div>
                    <span style="color: var(--text-secondary); font-size: 12px;">Placa del Automóvil:</span>
                    <div style="font-weight: 800; font-size: 16px; color: var(--accent-dark);">${this.escapeHtml(d.placaAuto)}</div>
                </div>
                <div>
                    <span style="color: var(--text-secondary); font-size: 12px;">Vehículo (Marca / Modelo / Color):</span>
                    <div style="font-weight: 600;">${this.escapeHtml([d.marcaAuto, d.modeloAuto, d.colorAuto].filter(Boolean).join(' · ') || '—')}</div>
                </div>
                <div>
                    <span style="color: var(--text-secondary); font-size: 12px;">Calificación Promedio:</span>
                    <div style="font-weight: 700; color: #D4A35B;">${d.valoracionPromedio ? d.valoracionPromedio.toFixed(1) + ' ★' : 'Sin viajes aún'}</div>
                </div>
                <div style="grid-column: span 2;">
                    <span style="color: var(--text-secondary); font-size: 12px;">UID de Firebase Authentication:</span>
                    <div style="font-weight: 600; font-family: monospace; font-size: 12.5px; color: var(--accent-dark);">${this.escapeHtml(d.firebaseUid || 'No vinculado aún (se vinculará al iniciar sesión)')}</div>
                </div>
            </div>
        `;

        let btnAprobar = '';
        let btnRechazar = '';

        if (d.estado === 'PENDIENTE') {
            btnAprobar = `<button type="button" class="btn" style="background: #34A853;" onclick="app.cerrarModalEvaluacion(); app.pedirCambioEstado(event, ${d.id}, 'HABILITADO')">✓ Aprobar y Habilitar Taxista</button>`;
            btnRechazar = `<button type="button" class="btn btn-outline" style="color: #EA4335; border-color: #EA4335;" onclick="app.cerrarModalEvaluacion(); app.pedirCambioEstado(event, ${d.id}, 'DESHABILITADO')">Rechazar Solicitud</button>`;
        } else if (d.estado === 'HABILITADO') {
            btnRechazar = `<button type="button" class="btn btn-outline" style="color: #EA4335; border-color: #EA4335;" onclick="app.cerrarModalEvaluacion(); app.pedirCambioEstado(event, ${d.id}, 'DESHABILITADO')">Deshabilitar / Suspender</button>`;
        } else {
            btnAprobar = `<button type="button" class="btn" style="background: #34A853;" onclick="app.cerrarModalEvaluacion(); app.pedirCambioEstado(event, ${d.id}, 'HABILITADO')">✓ Habilitar Conductor</button>`;
        }

        footerEl.innerHTML = `
            <button type="button" class="btn btn-outline" onclick="app.cerrarModalEvaluacion()">Cerrar</button>
            <button type="button" class="btn btn-outline" onclick="app.cerrarModalEvaluacion(); app.editarConductor(event, ${d.id})">Editar Datos</button>
            ${btnRechazar}
            ${btnAprobar}
        `;

        document.getElementById('modal-evaluacion').classList.add('show');
    },

    cerrarModalEvaluacion() {
        document.getElementById('modal-evaluacion').classList.remove('show');
    },

    pedirCambioEstado(event, id, nuevoEstado) {
        if (event) event.preventDefault();
        const d = this.drivers.find(x => x.id === id);
        if (!d) return;
        const nombre = `${d.nombres} ${d.apellidos}`;
        const textos = {
            HABILITADO: d.estado === 'PENDIENTE'
                ? ['Aprobar y Habilitar Conductor', `¿Confirmar la aprobación de ${nombre} (Placa ${d.placaAuto})? Podrá autenticarse y conectarse en la app móvil.`, 'Aprobar y Habilitar']
                : ['Habilitar conductor', `¿Volver a habilitar a ${nombre}? Podrá aceptar pedidos de taxi nuevamente.`, 'Habilitar'],
            DESHABILITADO: d.estado === 'PENDIENTE'
                ? ['Rechazar solicitud', `¿Rechazar el registro de ${nombre}? No podrá prestar servicios ni acceder a la app móvil.`, 'Rechazar Solicitud']
                : ['Deshabilitar conductor', `¿Deshabilitar a ${nombre}? Dejará de aparecer como disponible para los hoteles.`, 'Deshabilitar']
        }[nuevoEstado];

        this.cambioPendiente = { id, estado: nuevoEstado };
        document.getElementById('estado-titulo').textContent = textos[0];
        document.getElementById('estado-mensaje').textContent = textos[1];
        document.getElementById('estado-error').style.display = 'none';
        const btn = document.getElementById('btn-confirmar-estado');
        btn.textContent = textos[2];
        btn.disabled = false;
        btn.classList.toggle('btn-danger', nuevoEstado === 'DESHABILITADO');
        document.getElementById('modal-estado').classList.add('show');
    },

    cerrarModalEstado() {
        document.getElementById('modal-estado').classList.remove('show');
        this.cambioPendiente = null;
    },

    async confirmarCambioEstado() {
        if (!this.cambioPendiente) return;
        const { id, estado } = this.cambioPendiente;
        const btn = document.getElementById('btn-confirmar-estado');
        const errorEl = document.getElementById('estado-error');
        btn.disabled = true;
        errorEl.style.display = 'none';

        try {
            const response = await fetch(`/api/taxistas/${id}/estado`, {
                method: 'PATCH',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ estado })
            });
            if (!response.ok) {
                let msg = 'No se pudo cambiar el estado.';
                try { msg = (await response.json()).message || msg; } catch (e) { }
                throw new Error(msg);
            }
            const actualizado = await response.json();

            // Sincronizar también el estado en Firebase Realtime Database si el taxista tiene firebaseUid
            if (actualizado.firebaseUid && window.FIREBASE_CONFIG && window.FIREBASE_CONFIG.apiKey && window.FIREBASE_CONFIG.databaseURL && typeof firebase !== 'undefined') {
                try {
                    if (!firebase.apps || firebase.apps.length === 0) {
                        firebase.initializeApp(window.FIREBASE_CONFIG);
                    }
                    await firebase.database().ref('taxistas/' + actualizado.firebaseUid).update({
                        estado: actualizado.estado,
                        habilitado: actualizado.estado === 'HABILITADO'
                    });
                } catch (fbErr) {
                    console.warn('No se pudo actualizar estado en Firebase Database:', fbErr);
                }
            }

            this.drivers = this.drivers.map(d => d.id === id ? { ...d, ...actualizado } : d);
            this.cerrarModalEstado();
            const pendientes = this.drivers.filter(d => d.estado === 'PENDIENTE').length;
            this.actualizarBadgeSidebar(pendientes);
            this.renderDriversTable();
            this.mostrarToast(`${actualizado.nombres} ${actualizado.apellidos}: ${this.ETIQUETAS_ESTADO[actualizado.estado].texto}`);
        } catch (e) {
            errorEl.textContent = e.message;
            errorEl.style.display = 'block';
            btn.disabled = false;
        }
    },

    abrirModalNuevoConductor() {
        document.getElementById('modal-conductor-titulo').textContent = 'Registrar Nuevo Conductor';
        document.getElementById('form-conductor').reset();
        document.getElementById('inp-id').value = '';
        document.getElementById('form-error').style.display = 'none';
        document.getElementById('form-success').style.display = 'none';
        document.getElementById('modal-conductor').classList.add('show');
    },

    editarConductor(event, id) {
        if (event) event.preventDefault();
        const d = this.drivers.find(x => x.id === id);
        if (!d) return;

        document.getElementById('modal-conductor-titulo').textContent = `Editar Conductor: ${d.nombres} ${d.apellidos}`;
        document.getElementById('inp-id').value = d.id;
        document.getElementById('inp-nombres').value = d.nombres;
        document.getElementById('inp-apellidos').value = d.apellidos;
        document.getElementById('inp-tipoDoc').value = d.tipoDocumento || 'DNI';
        document.getElementById('inp-numDoc').value = d.numeroDocumento || '';
        document.getElementById('inp-fechaNac').value = d.fechaNacimiento || '';
        document.getElementById('inp-telefono').value = d.telefono || '';
        document.getElementById('inp-correo').value = d.correoElectronico || '';
        document.getElementById('inp-domicilio').value = d.domicilio || '';
        document.getElementById('inp-placa').value = d.placaAuto || '';
        if (document.getElementById('inp-marca')) document.getElementById('inp-marca').value = d.marcaAuto || '';
        if (document.getElementById('inp-modelo')) document.getElementById('inp-modelo').value = d.modeloAuto || '';
        if (document.getElementById('inp-color')) document.getElementById('inp-color').value = d.colorAuto || '';
        document.getElementById('inp-fotoUrl').value = d.fotoUrl || '';
        document.getElementById('inp-fotoAutoUrl').value = d.fotoAutoUrl || '';

        document.getElementById('form-error').style.display = 'none';
        document.getElementById('form-success').style.display = 'none';
        document.getElementById('modal-conductor').classList.add('show');
    },

    async submitConductor(event) {
        event.preventDefault();

        const errorEl = document.getElementById('form-error');
        const successEl = document.getElementById('form-success');
        const submitBtn = document.getElementById('btn-submit-conductor');
        
        errorEl.style.display = 'none';
        successEl.style.display = 'none';

        const id = document.getElementById('inp-id').value;
        const esEdicion = !!id;

        const payload = {
            nombres: document.getElementById('inp-nombres').value.trim(),
            apellidos: document.getElementById('inp-apellidos').value.trim(),
            tipoDocumento: document.getElementById('inp-tipoDoc').value,
            numeroDocumento: document.getElementById('inp-numDoc').value.trim(),
            fechaNacimiento: document.getElementById('inp-fechaNac').value,
            correoElectronico: document.getElementById('inp-correo').value.trim(),
            telefono: document.getElementById('inp-telefono').value.trim(),
            domicilio: document.getElementById('inp-domicilio').value.trim(),
            placaAuto: document.getElementById('inp-placa').value.trim().toUpperCase(),
            marcaAuto: document.getElementById('inp-marca')?.value.trim() || null,
            modeloAuto: document.getElementById('inp-modelo')?.value.trim() || null,
            colorAuto: document.getElementById('inp-color')?.value.trim() || null,
            fotoUrl: document.getElementById('inp-fotoUrl').value.trim(),
            fotoAutoUrl: document.getElementById('inp-fotoAutoUrl').value.trim()
        };

        submitBtn.disabled = true;
        submitBtn.textContent = esEdicion ? 'Actualizando...' : 'Registrando...';

        try {
            const url = esEdicion ? `/api/taxistas/${id}` : '/api/taxistas';
            const method = esEdicion ? 'PUT' : 'POST';

            const response = await fetch(url, {
                method: method,
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(payload)
            });

            if (!response.ok) {
                let errorMsg = 'Error al guardar los datos del conductor.';
                try {
                    const errorData = await response.json();
                    if (errorData.message) errorMsg = errorData.message;
                    else if (errorData.errores) errorMsg = Object.values(errorData.errores).join(', ');
                } catch (e) { }
                throw new Error(errorMsg);
            }

            successEl.textContent = esEdicion 
                ? '✓ Datos del conductor actualizados exitosamente.' 
                : '✓ Conductor registrado exitosamente. Estado: PENDIENTE de aprobación.';
            successEl.style.display = 'block';

            if (document.getElementById('aprobaciones-content')) {
                await this.loadAprobacionesData();
            } else {
                await this.loadConductoresData();
            }

            setTimeout(() => {
                document.getElementById('modal-conductor').classList.remove('show');
                successEl.style.display = 'none';
            }, 1200);

        } catch (error) {
            errorEl.textContent = error.message;
            errorEl.style.display = 'block';
        } finally {
            submitBtn.disabled = false;
            submitBtn.textContent = 'Guardar Conductor';
        }
    },

    mostrarToast(mensaje) {
        const toast = document.getElementById('toast');
        if (!toast) return;
        toast.textContent = '✓ ' + mensaje;
        toast.classList.add('show');
        clearTimeout(this._toastTimer);
        this._toastTimer = setTimeout(() => toast.classList.remove('show'), 3000);
    },

    // ═══════════════ Servicios de taxi ═══════════════
    viajes: [],
    filtroViaje: 'TODOS',
    _viajesTimer: null,

    ESTADOS_VIAJE: {
        SOLICITADO: { texto: 'Solicitado', clase: 'solicitado' },
        ASIGNADO: { texto: 'Asignado', clase: 'asignado' },
        EN_CAMINO: { texto: 'En camino', clase: 'en-camino' },
        EN_TRASLADO: { texto: 'En traslado', clase: 'en-traslado' },
        FINALIZADO: { texto: 'Finalizado', clase: 'finalizado' },
        CANCELADO: { texto: 'Cancelado', clase: 'cancelado' }
    },

    EN_CURSO: ['ASIGNADO', 'EN_CAMINO', 'EN_TRASLADO'],

    async loadViajesData() {
        const tbody = document.getElementById('viajes-tbody');
        if (!tbody) return;
        try {
            const response = await fetch('/api/viajes');
            if (!response.ok) throw new Error('HTTP ' + response.status);
            this.viajes = await response.json();
        } catch (e) {
            console.error(e);
            tbody.innerHTML = '<tr><td colspan="7" class="empty-row">No se pudo cargar los servicios. ¿Está corriendo la API?</td></tr>';
            return;
        }
        this.renderViajesTable();

        if (!this._viajesTimer) {
            this._viajesTimer = setInterval(() => this.loadViajesData(), 10000);
        }
    },

    setFiltroViaje(pill) {
        document.querySelectorAll('#filtro-viaje .pill').forEach(p => p.classList.remove('active'));
        pill.classList.add('active');
        this.filtroViaje = pill.dataset.grupo;
        this.pagination.viajes.page = 1;
        this.renderViajesTable();
    },

    formatearFecha(iso) {
        if (!iso) return '—';
        const d = new Date(iso);
        const meses = ['ene', 'feb', 'mar', 'abr', 'may', 'jun', 'jul', 'ago', 'sep', 'oct', 'nov', 'dic'];
        const hh = String(d.getHours()).padStart(2, '0');
        const mm = String(d.getMinutes()).padStart(2, '0');
        return `${d.getDate()} ${meses[d.getMonth()]} · ${hh}:${mm}`;
    },

    haceCuanto(iso) {
        const seg = Math.max(0, Math.round((Date.now() - new Date(iso).getTime()) / 1000));
        if (seg < 60) return `hace ${seg} s`;
        if (seg < 3600) return `hace ${Math.round(seg / 60)} min`;
        return `hace ${Math.round(seg / 3600)} h`;
    },

    renderViajesTable() {
        const tbody = document.getElementById('viajes-tbody');
        if (!tbody) return;

        const cuenta = estados => this.viajes.filter(v => estados.includes(v.estado)).length;
        const setStat = (id, n) => { const el = document.getElementById(id); if (el) el.textContent = n; };
        setStat('stat-solicitados', cuenta(['SOLICITADO']));
        setStat('stat-en-curso', cuenta(this.EN_CURSO));
        setStat('stat-finalizados', cuenta(['FINALIZADO']));
        setStat('stat-cancelados', cuenta(['CANCELADO']));

        const busqueda = (document.getElementById('buscar-viaje')?.value || '').trim().toLowerCase();
        const visibles = this.viajes.filter(v => {
            const grupo = this.filtroViaje;
            const pasaEstado = grupo === 'TODOS'
                || (grupo === 'EN_CURSO' ? this.EN_CURSO.includes(v.estado) : v.estado === grupo);
            const conductor = v.conductor ? `${v.conductor.nombres} ${v.conductor.apellidos} ${v.conductor.placaAuto}` : '';
            const texto = `${v.pasajero} ${v.codigoReserva} ${conductor}`.toLowerCase();
            return pasaEstado && (!busqueda || texto.includes(busqueda));
        });

        if (visibles.length === 0) {
            tbody.innerHTML = `<tr><td colspan="7" class="empty-row">${this.viajes.length === 0
                ? 'Aún no hay servicios de taxi solicitados.'
                : 'Ningún servicio coincide con el filtro.'}</td></tr>`;
        } else {
            const pag = this.pagination.viajes;
            const totalPages = Math.max(1, Math.ceil(visibles.length / pag.pageSize));
            if (pag.page > totalPages) pag.page = totalPages;
            const inicio = (pag.page - 1) * pag.pageSize;
            const paginaItems = visibles.slice(inicio, inicio + pag.pageSize);

            const e = t => this.escapeHtml(t);
            tbody.innerHTML = paginaItems.map(v => {
                const estado = this.ESTADOS_VIAJE[v.estado] || { texto: v.estado, clase: '' };
                const conductor = v.conductor
                    ? `<div><b>${e(v.conductor.nombres)} ${e(v.conductor.apellidos)}</b></div><div style="margin-top: 3px;"><span class="placa-badge">${e(v.conductor.placaAuto)}</span></div>`
                    : '<span class="muted">Sin asignar</span>';
                const ubicacion = v.ubicacion && this.EN_CURSO.includes(v.estado)
                    ? `<a class="action-link" target="_blank" rel="noopener"
                          href="https://www.google.com/maps/search/?api=1&query=${v.ubicacion.latitud},${v.ubicacion.longitud}">Ver en mapa</a>
                       <div style="font-size: 11.5px; color: var(--text-secondary); margin-top: 2px;">${this.haceCuanto(v.ubicacion.actualizada)}</div>`
                    : '<span class="muted">—</span>';
                return `
                    <tr>
                        <td class="text-center"><b>${v.id}</b></td>
                        <td><span style="color: var(--text-secondary); font-size: 12.5px; font-variant-numeric: tabular-nums;">${this.formatearFecha(v.fechaSolicitud)}</span></td>
                        <td>
                            <div style="font-weight: 700;">${e(v.pasajero)}</div>
                            <div style="font-size: 11.5px; color: var(--text-secondary); font-family: monospace;">${e(v.codigoReserva)}</div>
                        </td>
                        <td><span style="font-size: 13px;">${e(v.hotelNombre)} &rarr; ${e(v.aeropuerto)}</span></td>
                        <td>${conductor}</td>
                        <td><span class="badge ${estado.clase}">${estado.texto}</span></td>
                        <td>${ubicacion}</td>
                    </tr>`;
            }).join('');
        }

        this.renderPaginationControls('viajes', visibles.length, 'viajes-count', 'viajes-pagination-controls', 'servicio', 'servicios');
    },

    config: null,

    async loadConfiguracionData() {
        try {
            const response = await fetch('/api/configuracion');
            if (!response.ok) return;
            const data = await response.json();
            this.config = data;

            document.getElementById('tarifaBase').value = data.tarifaBase;
            document.getElementById('costoKm').value = data.costoPorKilometro;
            document.getElementById('costoMin').value = data.costoPorMinuto;
            document.getElementById('tarifaMin').value = data.tarifaMinima;
            document.getElementById('recargoNoc').value = data.recargoNocturnoPorcentaje;

            document.getElementById('comisionTexto').textContent = data.comisionPlataformaPorcentaje + '%';
            document.getElementById('comisionBarra').style.width = data.comisionPlataformaPorcentaje + '%';

            document.getElementById('zonaCusco').checked = data.zonaCuscoCentro;
            document.getElementById('zonaValle').checked = data.zonaValleSagrado;
            document.getElementById('zonaAero').checked = data.zonaAeropuerto;

            document.getElementById('alertCorreo').checked = data.alertasCorreo;
            document.getElementById('alertSms').checked = data.alertasSms;
            document.getElementById('alertPush').checked = data.notificacionesPush;
        } catch (e) {
            console.error(e);
        }
    },

    async guardarConfiguracion() {
        if (!this.config) return;
        const estadoEl = document.getElementById('config-estado');
        const btn = document.getElementById('btn-guardar-config');
        const payload = {
            ...this.config,
            tarifaBase: document.getElementById('tarifaBase').value,
            costoPorKilometro: document.getElementById('costoKm').value,
            costoPorMinuto: document.getElementById('costoMin').value,
            tarifaMinima: document.getElementById('tarifaMin').value,
            recargoNocturnoPorcentaje: parseInt(document.getElementById('recargoNoc').value, 10),
            zonaCuscoCentro: document.getElementById('zonaCusco').checked,
            zonaValleSagrado: document.getElementById('zonaValle').checked,
            zonaAeropuerto: document.getElementById('zonaAero').checked,
            alertasCorreo: document.getElementById('alertCorreo').checked,
            alertasSms: document.getElementById('alertSms').checked,
            notificacionesPush: document.getElementById('alertPush').checked
        };
        btn.disabled = true;
        try {
            const response = await fetch('/api/configuracion', {
                method: 'PUT',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(payload)
            });
            if (!response.ok) throw new Error('HTTP ' + response.status);
            this.config = await response.json();
            estadoEl.textContent = 'Configuración guardada.';
        } catch (e) {
            console.error(e);
            estadoEl.textContent = 'No se pudo guardar la configuración.';
        } finally {
            btn.disabled = false;
        }
    }
};

document.addEventListener('DOMContentLoaded', () => {
    app.init();
});
