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
            window.location.href = `/consulta-conductor?id=${id}`;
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
        } else if (document.getElementById('consulta-content')) {
            this.loadConsultaData();
        } else if (document.getElementById('administradores-content')) {
            this.loadAdministradoresData();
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

            const hoy = this.diaLima(new Date());
            const deHoy = viajes.filter(v => this.diaLima(v.fechaSolicitud) === hoy);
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
                                <div style="font-size: 11px; color: var(--text-secondary);"><span style="font-family: monospace;">${e(v.codigoReserva)}</span> · ${e(v.pasajero)}</div>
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
            // inline-grid (no inline-block) para que el CSS centre el numero dentro del circulo
            badge.style.display = 'inline-grid';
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

                // Botones a la vista (sin menú desplegable): la acción principal, Aprobar, destaca en dorado
                const acciones = `
                    <button type="button" class="btn btn-sm btn-outline" onclick="app.evaluarConductor(${d.id})">Evaluar</button>
                    <button type="button" class="btn btn-sm btn-danger-soft" onclick="app.pedirCambioEstado(null, ${d.id}, 'DESHABILITADO')">Rechazar</button>
                    <button type="button" class="btn btn-sm" onclick="app.pedirCambioEstado(null, ${d.id}, 'HABILITADO')">Aprobar</button>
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
            const texto = `${d.nombres} ${d.apellidos} ${d.placaAuto} ${doc} ${d.correoElectronico || ''}`.toLowerCase();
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
                                    <div class="driver-email" title="${this.escapeHtml(d.correoElectronico || '')}">${this.escapeHtml(d.correoElectronico || 'Sin correo')}</div>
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
                                    <option value="editar:${d.id}">✏️ Consultar y actualizar</option>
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

        const fotoBox = (url, alt, circulo) => url
            ? `<img src="${this.escapeHtml(url)}" alt="${alt}" class="${circulo ? 'expediente-foto-circulo' : ''}" style="${circulo ? '' : 'width: 100%; height: 160px; object-fit: cover; border-radius: 8px; border: 1px solid var(--border-color);'}">`
            : `<div class="${circulo ? 'expediente-foto-circulo vacia' : ''}" style="${circulo ? '' : 'height: 160px; display: flex; align-items: center; justify-content: center; border-radius: 8px; border: 1px dashed var(--border-color); color: var(--text-secondary); font-size: 13px;'}">Sin foto</div>`;
        const fotoUser = d.fotoUrl;
        const fotoAuto = d.fotoAutoUrl;

        bodyEl.innerHTML = `
            <div style="display: flex; gap: 20px; margin-bottom: 24px;">
                <div style="flex: 1; text-align: center; background: #FAF9F6; border: 1px solid var(--border-color); border-radius: 12px; padding: 14px;">
                    <div style="font-size: 11px; font-weight: 700; color: var(--text-secondary); text-transform: uppercase; margin-bottom: 8px;">Fotografía del Conductor</div>
                    ${fotoBox(fotoUser, 'Foto Conductor', true)}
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
                    <span style="color: var(--text-secondary); font-size: 12px;">El vehículo admite:</span>
                    <div style="font-weight: 600;">${[`${d.capacidadPasajeros || 4} pasajeros`, d.aceptaNinos !== false ? 'niños' : '', d.aceptaMascotas ? 'mascotas' : '', d.vehiculoAccesible ? 'accesible' : ''].filter(Boolean).join(' · ')}</div>
                </div>
                <div>
                    <span style="color: var(--text-secondary); font-size: 12px;">Calificación Promedio:</span>
                    <div style="font-weight: 700; color: #D4A35B;">${d.valoracionPromedio ? d.valoracionPromedio.toFixed(1) + ' ★' : 'Sin viajes aún'}</div>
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
            <a class="btn btn-outline" href="/consulta-conductor?id=${d.id}">Consultar y actualizar</a>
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

    sincronizarEstadoFirebase(t) {
        if (!t.firebaseUid || !window.FIREBASE_CONFIG || !window.FIREBASE_CONFIG.apiKey
            || !window.FIREBASE_CONFIG.databaseURL || typeof firebase === 'undefined') return;
        try {
            if (!firebase.apps || firebase.apps.length === 0) firebase.initializeApp(window.FIREBASE_CONFIG);
            firebase.database().ref('taxistas/' + t.firebaseUid)
                .update({ estado: t.estado, habilitado: t.estado === 'HABILITADO' })
                .catch(err => console.warn('No se pudo actualizar estado en Firebase Database:', err));
        } catch (err) {
            console.warn('No se pudo actualizar estado en Firebase Database:', err);
        }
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

            // Se refleja también en Firebase Realtime Database, pero sin esperar: si Firebase tarda o falla,
            // el cambio de estado (ya guardado en la base) no debe quedar colgado en pantalla.
            this.sincronizarEstadoFirebase(actualizado);

            this.drivers = this.drivers.map(d => d.id === id ? { ...d, ...actualizado } : d);
            this.cerrarModalEstado();
            const pendientes = this.drivers.filter(d => d.estado === 'PENDIENTE').length;
            this.actualizarBadgeSidebar(pendientes);
            this.renderDriversTable();
            if (document.getElementById('consulta-content')) { this.renderConsultaLista(); this.renderConsultaDetalle(); }
            this.mostrarToast(`${actualizado.nombres} ${actualizado.apellidos}: ${this.ETIQUETAS_ESTADO[actualizado.estado].texto}`);
        } catch (e) {
            errorEl.textContent = e.message;
            errorEl.style.display = 'block';
            btn.disabled = false;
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

    // Todas las fechas se muestran en hora de Lima, Perú, sin importar la zona del navegador
    ZONA_LIMA: 'America/Lima',

    formatearFecha(iso) {
        if (!iso) return '—';
        const meses = ['ene', 'feb', 'mar', 'abr', 'may', 'jun', 'jul', 'ago', 'sep', 'oct', 'nov', 'dic'];
        const partes = new Intl.DateTimeFormat('en-GB', {
            timeZone: this.ZONA_LIMA, day: 'numeric', month: 'numeric',
            hour: '2-digit', minute: '2-digit', hourCycle: 'h23'
        }).formatToParts(new Date(iso));
        const valor = tipo => partes.find(p => p.type === tipo).value;
        return `${Number(valor('day'))} ${meses[Number(valor('month')) - 1]} · ${valor('hour')}:${valor('minute')}`;
    },

    /** El día (AAAA-MM-DD) de una fecha según el calendario de Lima. */
    diaLima(fecha) {
        return new Date(fecha).toLocaleDateString('en-CA', { timeZone: this.ZONA_LIMA });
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
                        <td><b style="font-family: monospace; font-size: 12.5px;">${e(v.codigoReserva)}</b></td>
                        <td><span style="color: var(--text-secondary); font-size: 12.5px; font-variant-numeric: tabular-nums;">${this.formatearFecha(v.fechaSolicitud)}</span></td>
                        <td><div style="font-weight: 700;">${e(v.pasajero)}</div></td>
                        <td><span style="font-size: 13px;">${v.sentido === 'AEROPUERTO_HOTEL'
                            ? `${e(v.aeropuerto)} &rarr; ${e(v.hotelNombre)}`
                            : `${e(v.hotelNombre)} &rarr; ${e(v.aeropuerto)}`}</span></td>
                        <td>${conductor}</td>
                        <td><span class="badge ${estado.clase}">${estado.texto}</span></td>
                        <td>${ubicacion}</td>
                    </tr>`;
            }).join('');
        }

        this.renderPaginationControls('viajes', visibles.length, 'viajes-count', 'viajes-pagination-controls', 'servicio', 'servicios');
    },

    // ═══════════════ Consulta y actualización de conductores (Superadmin) ═══════════════
    CAMPOS_CONSULTA: {
        nombres: 'cons-nombres', apellidos: 'cons-apellidos', tipoDocumento: 'cons-tipoDoc',
        numeroDocumento: 'cons-numDoc', fechaNacimiento: 'cons-fechaNac', telefono: 'cons-telefono',
        correoElectronico: 'cons-correo', domicilio: 'cons-domicilio', placaAuto: 'cons-placa',
        marcaAuto: 'cons-marca', modeloAuto: 'cons-modelo', colorAuto: 'cons-color'
    },
    consultaId: null,
    filtroConsulta: 'TODOS',

    async loadConsultaData() {
        const lista = document.getElementById('consulta-resultados');
        if (!lista) return;
        try {
            const response = await fetch('/api/taxistas');
            if (!response.ok) throw new Error('HTTP ' + response.status);
            this.drivers = await response.json();
        } catch (e) {
            console.error(e);
            this.drivers = [];
            lista.innerHTML = '<div class="empty-row">No se pudo cargar la lista de conductores.</div>';
            return;
        }
        this.actualizarBadgeSidebar(this.drivers.filter(d => d.estado === 'PENDIENTE').length);
        HGValidar.enlazar(this.CAMPOS_CONSULTA);
        this.renderConsultaLista();
        const id = Number(new URLSearchParams(window.location.search).get('id'));
        if (id && this.drivers.some(d => d.id === id)) this.seleccionarConsulta(id);
    },

    setFiltroConsulta(pill) {
        document.querySelectorAll('#consulta-filtro-estado .pill').forEach(p => p.classList.remove('active'));
        pill.classList.add('active');
        this.filtroConsulta = pill.dataset.estado;
        this.renderConsultaLista();
    },

    renderConsultaLista() {
        const cont = document.getElementById('consulta-resultados');
        if (!cont) return;
        const q = (document.getElementById('consulta-buscar')?.value || '').trim().toLowerCase();
        const visibles = (this.drivers || []).filter(d => {
            if (this.filtroConsulta !== 'TODOS' && d.estado !== this.filtroConsulta) return false;
            const texto = `${d.nombres} ${d.apellidos} ${d.numeroDocumento} ${d.placaAuto} ${d.correoElectronico} ${d.telefono}`.toLowerCase();
            return !q || texto.includes(q);
        });
        const e = t => this.escapeHtml(t);
        cont.innerHTML = visibles.length === 0
            ? '<div class="empty-row">Ningún conductor coincide con la búsqueda.</div>'
            : visibles.map(d => {
                const et = this.ETIQUETAS_ESTADO[d.estado] || { texto: d.estado, clase: '' };
                return `
                    <button type="button" class="consulta-item ${d.id === this.consultaId ? 'activo' : ''}" onclick="app.seleccionarConsulta(${d.id})">
                        ${this.avatarHtml(d)}
                        <span class="consulta-item-texto">
                            <b>${e(d.nombres)} ${e(d.apellidos)}</b>
                            <small>${e(d.tipoDocumento || '')} ${e(d.numeroDocumento || '')} · ${e(d.placaAuto || '')}</small>
                        </span>
                        <span class="badge ${et.clase}">${d.estado === 'PENDIENTE' ? 'Pendiente' : et.texto}</span>
                    </button>`;
            }).join('');
        const conteo = document.getElementById('consulta-conteo');
        if (conteo) conteo.textContent = `${visibles.length} de ${(this.drivers || []).length} conductores`;
    },

    seleccionarConsulta(id) {
        this.consultaId = id;
        const url = new URL(window.location.href);
        url.searchParams.set('id', id);
        window.history.replaceState(null, '', url);
        this.renderConsultaLista();
        this.renderConsultaDetalle();
    },

    renderConsultaDetalle() {
        const d = (this.drivers || []).find(x => x.id === this.consultaId);
        if (!d) return;
        const e = t => this.escapeHtml(t);
        document.getElementById('consulta-vacio').style.display = 'none';
        document.getElementById('consulta-detalle').style.display = 'block';

        const et = this.ETIQUETAS_ESTADO[d.estado] || { texto: d.estado, clase: '' };
        document.getElementById('ficha-avatar').innerHTML = this.avatarHtml(d);
        document.getElementById('ficha-nombre').textContent = `${d.nombres} ${d.apellidos}`;
        document.getElementById('ficha-sub').textContent =
            `Placa ${d.placaAuto || '—'} · Registrado el ${this.formatearFechaRegistro(d.fechaRegistro)}`;
        const badge = document.getElementById('ficha-badge');
        badge.className = `badge ${et.clase}`;
        badge.textContent = et.texto;

        const foto = (url, alt, circulo) => url
            ? `<img src="${e(url)}" alt="${alt}" class="ficha-foto${circulo ? ' circulo' : ''}">`
            : `<div class="ficha-foto${circulo ? ' circulo' : ''} vacia">Sin foto</div>`;
        document.getElementById('ficha-foto-conductor').innerHTML = foto(d.fotoUrl, 'Foto del conductor', true);
        document.getElementById('ficha-foto-auto').innerHTML = foto(d.fotoAutoUrl, 'Foto del vehículo');

        const dato = (etiqueta, valor, ancho2) => `
            <div ${ancho2 ? 'style="grid-column: span 2;"' : ''}>
                <span class="ficha-etiqueta">${etiqueta}</span>
                <div class="ficha-valor">${valor}</div>
            </div>`;
        const vehiculo = [d.marcaAuto, d.modeloAuto, d.colorAuto].filter(Boolean).join(' · ') || '—';
        document.getElementById('ficha-datos').innerHTML = [
            dato('Documento', `${e(d.tipoDocumento || '—')}: ${e(d.numeroDocumento || '—')}`),
            dato('Fecha de nacimiento', e(d.fechaNacimiento || '—')),
            dato('Correo electrónico', e(d.correoElectronico || '—')),
            dato('Teléfono', e(d.telefono || '—')),
            dato('Domicilio', e(d.domicilio || '—'), true),
            dato('Placa', `<span class="placa-badge">${e(d.placaAuto || '—')}</span>`),
            dato('Vehículo (marca · modelo · color)', e(vehiculo)),
            dato('Calificación promedio', d.valoracionPromedio ? `${d.valoracionPromedio.toFixed(1)} ★` : 'Sin calificaciones aún')
        ].join('');

        // Estado y acciones
        const textos = {
            PENDIENTE: 'Solicitud pendiente: el conductor aún no puede recibir servicios hasta que lo apruebes.',
            HABILITADO: 'Habilitado: puede iniciar sesión y recibir servicios de taxi.',
            DESHABILITADO: 'Deshabilitado: no puede iniciar sesión ni recibir servicios.'
        };
        document.getElementById('ficha-estado-texto').textContent = textos[d.estado] || '';
        document.getElementById('ficha-estado-acciones').innerHTML = (this.ACCIONES_ESTADO[d.estado] || []).map(a =>
            `<button type="button" class="btn ${a.clase === 'danger' ? 'btn-danger' : ''}" onclick="app.pedirCambioEstado(null, ${d.id}, '${a.estado}')">${a.texto}</button>`
        ).join('');

        this.llenarFormularioConsulta(d);
        this.cargarServiciosConductor(d.id);
    },

    llenarFormularioConsulta(d) {
        const set = (id, v) => { document.getElementById(id).value = v == null ? '' : v; };
        document.getElementById('cons-id').value = d.id;
        set('cons-nombres', d.nombres);
        set('cons-apellidos', d.apellidos);
        set('cons-tipoDoc', d.tipoDocumento || 'DNI');
        document.getElementById('cons-tipoDoc').dispatchEvent(new Event('change')); // ajusta el largo del documento
        set('cons-numDoc', d.numeroDocumento);
        set('cons-fechaNac', d.fechaNacimiento);
        set('cons-telefono', d.telefono);
        set('cons-correo', d.correoElectronico);
        set('cons-domicilio', d.domicilio);
        set('cons-placa', d.placaAuto);
        set('cons-marca', d.marcaAuto);
        set('cons-modelo', d.modeloAuto);
        set('cons-color', d.colorAuto);
        HGValidar.limpiar(this.CAMPOS_CONSULTA);
        document.getElementById('cons-error').style.display = 'none';
    },

    restaurarConsulta() {
        const d = (this.drivers || []).find(x => x.id === this.consultaId);
        if (d) this.llenarFormularioConsulta(d);
    },

    async guardarConsulta(event) {
        event.preventDefault();
        const errorEl = document.getElementById('cons-error');
        const btn = document.getElementById('cons-guardar');
        errorEl.style.display = 'none';

        const errores = HGValidar.validarTaxista(HGValidar.leer(this.CAMPOS_CONSULTA), {});
        if (HGValidar.mostrar(this.CAMPOS_CONSULTA, errores)) {
            errorEl.textContent = 'Revisa los campos marcados en rojo antes de guardar.';
            errorEl.style.display = 'block';
            return;
        }

        const v = id => document.getElementById(id).value.trim();
        const payload = {
            nombres: v('cons-nombres'), apellidos: v('cons-apellidos'),
            tipoDocumento: v('cons-tipoDoc'), numeroDocumento: v('cons-numDoc'),
            fechaNacimiento: v('cons-fechaNac'), correoElectronico: v('cons-correo'),
            telefono: v('cons-telefono'), domicilio: v('cons-domicilio'),
            placaAuto: v('cons-placa').toUpperCase(),
            marcaAuto: v('cons-marca') || null, modeloAuto: v('cons-modelo') || null, colorAuto: v('cons-color') || null
        };

        btn.disabled = true;
        btn.textContent = 'Guardando...';
        try {
            const response = await fetch(`/api/taxistas/${this.consultaId}`, {
                method: 'PUT',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(payload)
            });
            if (!response.ok) {
                let msg = 'No se pudo guardar la información del conductor.';
                try {
                    const data = await response.json();
                    if (data.message) msg = data.message;
                } catch (e) { }
                throw new Error(msg);
            }
            const actualizado = await response.json();
            this.drivers = this.drivers.map(d => d.id === actualizado.id ? { ...d, ...actualizado } : d);
            this.renderConsultaLista();
            this.renderConsultaDetalle();
            this.mostrarToast('Información del conductor actualizada');
        } catch (e) {
            errorEl.textContent = e.message;
            errorEl.style.display = 'block';
        } finally {
            btn.disabled = false;
            btn.textContent = 'Guardar cambios';
        }
    },

    async cargarServiciosConductor(id) {
        const tbody = document.getElementById('ficha-servicios');
        if (!tbody) return;
        tbody.innerHTML = '<tr><td colspan="4" class="empty-row">Cargando...</td></tr>';
        try {
            const response = await fetch(`/api/viajes?taxistaId=${id}`);
            if (!response.ok) throw new Error('HTTP ' + response.status);
            const viajes = (await response.json()).slice(0, 6);
            if (id !== this.consultaId) return; // se eligió otro conductor mientras cargaba
            const e = t => this.escapeHtml(t);
            tbody.innerHTML = viajes.length === 0
                ? '<tr><td colspan="4" class="empty-row">Este conductor aún no tiene servicios.</td></tr>'
                : viajes.map(v => {
                    const est = this.ESTADOS_VIAJE[v.estado] || { texto: v.estado, clase: '' };
                    return `<tr>
                        <td><b style="font-family: monospace; font-size: 12.5px;">${e(v.codigoReserva)}</b></td>
                        <td><span style="color: var(--text-secondary); font-size: 12.5px;">${this.formatearFecha(v.fechaSolicitud)}</span></td>
                        <td>${e(v.pasajero)}</td>
                        <td><span class="badge ${est.clase}">${est.texto}</span></td>
                    </tr>`;
                }).join('');
        } catch (err) {
            tbody.innerHTML = '<tr><td colspan="4" class="empty-row">No se pudieron cargar los servicios.</td></tr>';
        }
    },

    // ═══════════════ Administradores de hotel (Superadmin) ═══════════════
    administradores: [],
    hoteles: [],
    resetId: null,
    CAMPOS_ADMIN: { nombres: 'adm-nombres', apellidos: 'adm-apellidos', correoElectronico: 'adm-correo', telefono: 'adm-telefono' },

    cerrarModal(id) {
        document.getElementById(id).classList.remove('show');
    },

    async loadAdministradoresData() {
        const tbody = document.getElementById('administradores-tbody');
        if (!tbody) return;
        try {
            const [rA, rH] = await Promise.all([fetch('/api/administradores'), fetch('/api/hoteles')]);
            if (!rA.ok) throw new Error('HTTP ' + rA.status);
            this.administradores = await rA.json();
            this.hoteles = rH.ok ? await rH.json() : [];
        } catch (e) {
            console.error(e);
            tbody.innerHTML = '<tr><td colspan="6" class="empty-row">No se pudo cargar la lista de administradores.</td></tr>';
            return;
        }
        const sel = document.getElementById('adm-hotel');
        sel.innerHTML = '<option value="">Sin hotel asignado</option>' +
            this.hoteles.map(h => `<option value="${h.id}">${this.escapeHtml(h.nombre)}</option>`).join('');
        if (!this._admEnlazado) {
            HGValidar.enlazar({ ...this.CAMPOS_ADMIN });
            this._admEnlazado = true;
        }
        this.renderAdministradores();
    },

    renderAdministradores() {
        const tbody = document.getElementById('administradores-tbody');
        if (!tbody) return;
        const q = (document.getElementById('buscar-admin')?.value || '').trim().toLowerCase();
        const visibles = this.administradores.filter(a =>
            !q || `${a.nombres} ${a.apellidos} ${a.correo} ${a.hotelNombre || ''}`.toLowerCase().includes(q));
        const e = t => this.escapeHtml(t);
        tbody.innerHTML = visibles.length === 0
            ? `<tr><td colspan="6" class="empty-row">${this.administradores.length === 0
                ? 'Aún no hay administradores. Crea el primero con «Nuevo administrador».'
                : 'Ningún administrador coincide con la búsqueda.'}</td></tr>`
            : visibles.map(a => `
                <tr>
                    <td>
                        <div style="font-weight: 700;">${e(a.nombres)} ${e(a.apellidos)}</div>
                        <div style="font-size: 11.5px; color: var(--text-secondary); margin-top: 2px;">${e(a.correo)}</div>
                    </td>
                    <td>${a.rol === 'SUPERADMIN' ? '<span class="badge active">Superadministrador</span>' : (a.hotelNombre ? e(a.hotelNombre) : '<span class="muted">Sin asignar</span>')}</td>
                    <td><span class="badge ${a.activo ? 'active' : 'suspended'}">${a.activo ? 'Activa' : 'Desactivada'}</span></td>
                    <td><span class="badge ${a.debeCambiarPassword ? 'inactive' : 'active'}">${a.debeCambiarPassword ? 'Temporal sin cambiar' : 'Cambiada por el admin'}</span></td>
                    <td><span style="color: var(--text-secondary); font-size: 12.5px;">${this.formatearFechaRegistro(a.fechaCreacion)}</span></td>
                    <td class="text-right">
                        <div class="table-actions">
                            <select class="action-select" onchange="app.accionAdmin(this)">
                                <option value="" disabled selected>Acciones ▾</option>
                                <option value="reset:${a.id}">🔑 Nueva contraseña temporal</option>
                                <option value="activo:${a.id}:${a.activo ? 'false' : 'true'}">${a.activo ? '⛔ Desactivar cuenta' : '✓ Activar cuenta'}</option>
                            </select>
                        </div>
                    </td>
                </tr>`).join('');
        const c = document.getElementById('administradores-count');
        if (c) c.textContent = `${visibles.length} de ${this.administradores.length} administradores`;
    },

    accionAdmin(selectEl) {
        const val = selectEl.value;
        selectEl.selectedIndex = 0;
        const [cmd, idTxt, extra] = val.split(':');
        const id = Number(idTxt);
        if (cmd === 'reset') this.abrirReset(id);
        else if (cmd === 'activo') this.cambiarActivoAdmin(id, extra === 'true');
    },

    generarPasswordAdmin(inputId) {
        document.getElementById(inputId).value = HGValidar.generarPassword();
    },

    alCambiarRolAdmin() {
        const superadmin = document.getElementById('adm-rol').value === 'SUPERADMIN';
        document.getElementById('adm-hotel-grupo').style.display = superadmin ? 'none' : '';
        if (superadmin) document.getElementById('adm-hotel').value = '';
    },

    abrirModalAdmin() {
        document.getElementById('form-admin').reset();
        this.alCambiarRolAdmin();
        HGValidar.limpiar({ ...this.CAMPOS_ADMIN, password: 'adm-password' });
        document.getElementById('adm-error').style.display = 'none';
        this.generarPasswordAdmin('adm-password');
        document.getElementById('modal-admin').classList.add('show');
    },

    async submitAdmin(event) {
        event.preventDefault();
        const errorEl = document.getElementById('adm-error');
        const btn = document.getElementById('adm-guardar');
        errorEl.style.display = 'none';

        const v = id => document.getElementById(id).value.trim();
        const errores = {};
        const base = HGValidar.validarTaxista({
            nombres: v('adm-nombres'), apellidos: v('adm-apellidos'), correoElectronico: v('adm-correo'),
            telefono: v('adm-telefono') || '+51 900 000 000', // el teléfono es opcional aquí
            tipoDocumento: 'DNI', numeroDocumento: '00000000', fechaNacimiento: '1990-01-01',
            domicilio: 'xxxxx', placaAuto: 'AAA-111'
        });
        ['nombres', 'apellidos', 'correoElectronico'].forEach(c => { if (base[c]) errores[c] = base[c]; });
        if (v('adm-telefono') && base.telefono) errores.telefono = base.telefono;
        const pw = document.getElementById('adm-password').value;
        const errPw = HGValidar.validarPassword(pw);
        if (errPw) errores.password = errPw;
        if (HGValidar.mostrar({ ...this.CAMPOS_ADMIN, password: 'adm-password' }, errores)) {
            errorEl.textContent = 'Revisa los campos marcados en rojo.';
            errorEl.style.display = 'block';
            return;
        }

        btn.disabled = true;
        btn.textContent = 'Creando...';
        try {
            const response = await fetch('/api/administradores', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({
                    nombres: v('adm-nombres'), apellidos: v('adm-apellidos'), correo: v('adm-correo'),
                    telefono: v('adm-telefono') || null,
                    rol: document.getElementById('adm-rol').value,
                    hotelId: document.getElementById('adm-hotel').value ? Number(document.getElementById('adm-hotel').value) : null,
                    passwordTemporal: pw
                })
            });
            const data = await response.json().catch(() => ({}));
            if (!response.ok) throw new Error(data.message || 'No se pudo crear el administrador.');
            this.cerrarModal('modal-admin');
            await this.loadAdministradoresData();
            this.mostrarResultado(data.administrador.rol === 'SUPERADMIN' ? 'Superadministrador creado' : 'Administrador creado',
                `Se creó la cuenta de ${data.administrador.nombres} ${data.administrador.apellidos} (${data.administrador.correo}).`,
                data);
        } catch (e) {
            errorEl.textContent = e.message;
            errorEl.style.display = 'block';
        } finally {
            btn.disabled = false;
            btn.textContent = 'Crear y enviar por correo';
        }
    },

    abrirReset(id) {
        const a = this.administradores.find(x => x.id === id);
        if (!a) return;
        this.resetId = id;
        document.getElementById('reset-texto').textContent =
            `Se creará una contraseña temporal nueva para ${a.nombres} ${a.apellidos}. La anterior dejará de funcionar y se la enviamos por correo.`;
        this.generarPasswordAdmin('reset-password');
        document.getElementById('reset-error').style.display = 'none';
        document.getElementById('modal-reset').classList.add('show');
    },

    async confirmarReset() {
        const errorEl = document.getElementById('reset-error');
        const btn = document.getElementById('reset-guardar');
        const pw = document.getElementById('reset-password').value;
        errorEl.style.display = 'none';
        const errPw = HGValidar.validarPassword(pw);
        if (errPw) { errorEl.textContent = errPw; errorEl.style.display = 'block'; return; }

        btn.disabled = true;
        try {
            const response = await fetch(`/api/administradores/${this.resetId}/restablecer`, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ passwordTemporal: pw })
            });
            const data = await response.json().catch(() => ({}));
            if (!response.ok) throw new Error(data.message || 'No se pudo restablecer la contraseña.');
            this.cerrarModal('modal-reset');
            await this.loadAdministradoresData();
            this.mostrarResultado('Contraseña temporal creada',
                `${data.administrador.nombres} ${data.administrador.apellidos} deberá cambiarla en su próximo ingreso.`, data);
        } catch (e) {
            errorEl.textContent = e.message;
            errorEl.style.display = 'block';
        } finally {
            btn.disabled = false;
        }
    },

    mostrarResultado(titulo, texto, data) {
        document.getElementById('resultado-titulo').textContent = titulo;
        document.getElementById('resultado-texto').textContent = texto;
        document.getElementById('resultado-password').textContent = data.passwordTemporal;
        document.getElementById('resultado-aviso').textContent = data.correoConfigurado
            ? `Enviamos un correo de bienvenida a ${data.administrador.correo} con estos datos. Guarda esta contraseña: no volverá a mostrarse.`
            : 'El servidor de correo aún no está configurado, así que NO se envió ningún correo. Entrega esta contraseña al administrador por otro medio. No volverá a mostrarse.';
        document.getElementById('modal-resultado').classList.add('show');
    },

    async copiarPassword() {
        const pw = document.getElementById('resultado-password').textContent;
        try {
            await navigator.clipboard.writeText(pw);
            this.mostrarToast('Contraseña copiada');
        } catch (e) {
            window.prompt('Copia la contraseña:', pw);
        }
    },

    async cambiarActivoAdmin(id, activo) {
        try {
            const response = await fetch(`/api/administradores/${id}/activo`, {
                method: 'PATCH',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ activo })
            });
            if (!response.ok) throw new Error((await response.json().catch(() => ({}))).message || 'No se pudo cambiar el estado.');
            await this.loadAdministradoresData();
            this.mostrarToast(activo ? 'Cuenta activada' : 'Cuenta desactivada');
        } catch (e) {
            this.mostrarToast(e.message);
        }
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
