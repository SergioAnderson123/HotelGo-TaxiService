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
        } else if (document.getElementById('hoteles-content')) {
            this.loadHotelesData();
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
        const filtro = this.filtroEstadoAprobaciones || 'PENDIENTE';

        const filtrados = todosDrivers.filter(d => {
            const estado = (d.estado || '').toUpperCase();
            if (filtro === 'TODOS') return true;
            return estado === filtro;
        });

        const visibles = filtrados.filter(d => {
            const doc = d.numeroDocumento || '';
            const texto = `${d.nombres || ''} ${d.apellidos || ''} ${d.placaAuto || ''} ${doc} ${d.correoElectronico || ''}`.toLowerCase();
            return !busqueda || texto.includes(busqueda);
        });

        const totalPendientes = todosDrivers.filter(d => (d.estado || '').toUpperCase() === 'PENDIENTE').length;

        if (visibles.length === 0) {
            let mensaje = 'Ninguna solicitud coincide con la búsqueda.';
            if (!busqueda) {
                if (filtro === 'PENDIENTE') {
                    mensaje = '✓ No hay solicitudes pendientes de evaluación en este momento (puedes ver solicitudes anteriores en la pestaña "Aprobados" o "Todas").';
                } else {
                    mensaje = `No hay solicitudes registradas con estado ${filtro}.`;
                }
            }
            tbody.innerHTML = `<tr><td colspan="6" class="empty-row">${mensaje}</td></tr>`;
        } else {
            tbody.innerHTML = visibles.map(d => {
                const fechaReg = this.formatearFechaRegistro(d.fechaRegistro);
                const docTexto = d.tipoDocumento ? `${d.tipoDocumento}: <b>${this.escapeHtml(d.numeroDocumento)}</b>` : (d.numeroDocumento || '—');
                const etiqueta = this.ETIQUETAS_ESTADO[d.estado] || { texto: d.estado, clase: 'inactive' };

                let acciones = '';
                if (d.estado === 'PENDIENTE') {
                    acciones = `
                        <button class="btn btn-outline" style="padding: 4px 10px; font-size: 12px;" onclick="app.evaluarConductor(${d.id})">
                            Evaluar Expediente
                        </button>
                        <a href="#" class="action-link success" onclick="app.pedirCambioEstado(event, ${d.id}, 'HABILITADO')">Aprobar</a>
                        <a href="#" class="action-link danger" onclick="app.pedirCambioEstado(event, ${d.id}, 'DESHABILITADO')">Rechazar</a>
                    `;
                } else if (d.estado === 'HABILITADO') {
                    acciones = `
                        <button class="btn btn-outline" style="padding: 4px 10px; font-size: 12px;" onclick="app.evaluarConductor(${d.id})">
                            Ver Expediente
                        </button>
                        <a href="#" class="action-link danger" onclick="app.pedirCambioEstado(event, ${d.id}, 'DESHABILITADO')">Deshabilitar</a>
                    `;
                } else {
                    acciones = `
                        <button class="btn btn-outline" style="padding: 4px 10px; font-size: 12px;" onclick="app.evaluarConductor(${d.id})">
                            Ver Expediente
                        </button>
                        <a href="#" class="action-link success" onclick="app.pedirCambioEstado(event, ${d.id}, 'HABILITADO')">Habilitar</a>
                    `;
                }

                return `
                    <tr>
                        <td>
                            <div class="driver-info">
                                ${this.avatarHtml(d)}
                                <div>
                                    <b>${this.escapeHtml(d.nombres)} ${this.escapeHtml(d.apellidos)}</b>
                                    <div style="font-size: 11px; color: var(--text-secondary);">${this.escapeHtml(d.telefono || '')}</div>
                                </div>
                            </div>
                        </td>
                        <td><small>${docTexto}</small></td>
                        <td>
                            <span style="font-weight: 700; letter-spacing: 0.5px;">${this.escapeHtml(d.placaAuto)}</span>
                        </td>
                        <td><small style="color: var(--text-secondary);">${fechaReg}</small></td>
                        <td><span class="badge ${etiqueta.clase}">${etiqueta.texto}</span></td>
                        <td>
                            <div style="display: flex; gap: 8px; align-items: center; flex-wrap: wrap;">
                                ${acciones}
                            </div>
                        </td>
                    </tr>`;
            }).join('');
        }

        const countEl = document.getElementById('aprobaciones-count');
        if (countEl) {
            countEl.textContent = `Mostrando ${visibles.length} de ${filtrados.length} solicitud${filtrados.length === 1 ? '' : 'es'} (${totalPendientes} pendiente${totalPendientes === 1 ? '' : 's'})`;
        }
    },

    // ═══════════════ Subsección 2: Conductores (Los que ya fueron aprobados) ═══════════════
    filtroEstadoAprobados: 'TODOS',

    setFiltroEstadoAprobados(pill) {
        document.querySelectorAll('#filtro-estado-aprobados .pill').forEach(p => p.classList.remove('active'));
        pill.classList.add('active');
        this.filtroEstadoAprobados = pill.dataset.estado;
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

        // Lista de todos los conductores registrados en el sistema
        const todos = this.drivers || [];

        const busqueda = (document.getElementById('buscar-conductor')?.value || '').trim().toLowerCase();
        const visibles = todos.filter(d => {
            const pasaEstado = this.filtroEstadoAprobados === 'TODOS' || d.estado === this.filtroEstadoAprobados;
            const doc = d.numeroDocumento || '';
            const texto = `${d.nombres} ${d.apellidos} ${d.placaAuto} ${doc}`.toLowerCase();
            return pasaEstado && (!busqueda || texto.includes(busqueda));
        });

        if (visibles.length === 0) {
            tbody.innerHTML = `<tr><td colspan="7" class="empty-row">${todos.length === 0
                ? 'Aún no hay conductores registrados.'
                : 'Ningún conductor coincide con el filtro.'}</td></tr>`;
        } else {
            tbody.innerHTML = visibles.map(d => {
                const etiqueta = this.ETIQUETAS_ESTADO[d.estado] || { texto: d.estado, clase: '' };
                let accionCambio = '';
                if (d.estado === 'HABILITADO') {
                    accionCambio = `<a href="#" class="action-link danger" onclick="app.pedirCambioEstado(event, ${d.id}, 'DESHABILITADO')">Deshabilitar</a>`;
                } else if (d.estado === 'PENDIENTE') {
                    accionCambio = `<a href="#" class="action-link success" onclick="app.pedirCambioEstado(event, ${d.id}, 'HABILITADO')">Aprobar</a>`;
                } else {
                    accionCambio = `<a href="#" class="action-link success" onclick="app.pedirCambioEstado(event, ${d.id}, 'HABILITADO')">Habilitar</a>`;
                }

                const fechaReg = this.formatearFechaRegistro(d.fechaRegistro);
                const docTexto = d.tipoDocumento ? `${d.tipoDocumento}: <b>${this.escapeHtml(d.numeroDocumento)}</b>` : (d.numeroDocumento || '—');

                return `
                    <tr>
                        <td>
                            <div class="driver-info">
                                ${this.avatarHtml(d)}
                                <div>
                                    <b>${this.escapeHtml(d.nombres)} ${this.escapeHtml(d.apellidos)}</b>
                                    <div style="font-size: 11px; color: var(--text-secondary);">${this.escapeHtml(d.telefono || '')}</div>
                                </div>
                            </div>
                        </td>
                        <td><small>${docTexto}</small></td>
                        <td>
                            <span style="font-weight: 700; letter-spacing: 0.5px;">${this.escapeHtml(d.placaAuto)}</span>
                        </td>
                        <td><span class="badge ${etiqueta.clase}">${etiqueta.texto}</span></td>
                        <td>${d.valoracionPromedio ? d.valoracionPromedio.toFixed(1) + ' ★' : '<span style="color: #999;">Nuevo</span>'}</td>
                        <td><small style="color: var(--text-secondary);">${fechaReg}</small></td>
                        <td>
                            <div style="display: flex; gap: 8px; align-items: center; flex-wrap: wrap;">
                                <button class="btn btn-outline" style="padding: 4px 10px; font-size: 12px;" onclick="app.evaluarConductor(${d.id})">
                                    Ver Expediente
                                </button>
                                ${accionCambio}
                                <a href="#" class="action-link" onclick="app.editarConductor(event, ${d.id})">Editar</a>
                            </div>
                        </td>
                    </tr>`;
            }).join('');
        }

        const countEl = document.getElementById('conductores-count');
        if (countEl) countEl.textContent = `Mostrando ${visibles.length} de ${todos.length} conductores`;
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
            const e = t => this.escapeHtml(t);
            tbody.innerHTML = visibles.map(v => {
                const estado = this.ESTADOS_VIAJE[v.estado] || { texto: v.estado, clase: '' };
                const conductor = v.conductor
                    ? `<b>${e(v.conductor.nombres)} ${e(v.conductor.apellidos)}</b><br><small>${e(v.conductor.placaAuto)}</small>`
                    : '<span class="muted">Sin asignar</span>';
                const ubicacion = v.ubicacion && this.EN_CURSO.includes(v.estado)
                    ? `<a class="action-link" target="_blank" rel="noopener"
                          href="https://www.google.com/maps/search/?api=1&query=${v.ubicacion.latitud},${v.ubicacion.longitud}">Ver en mapa</a>
                       <br><small>${this.haceCuanto(v.ubicacion.actualizada)}</small>`
                    : '<span class="muted">—</span>';
                return `
                    <tr>
                        <td><b>${v.id}</b></td>
                        <td>${this.formatearFecha(v.fechaSolicitud)}</td>
                        <td>${e(v.pasajero)}<br><small>${e(v.codigoReserva)}</small></td>
                        <td>${e(v.hotelNombre)} → ${e(v.aeropuerto)}</td>
                        <td>${conductor}</td>
                        <td><span class="badge ${estado.clase}">${estado.texto}</span></td>
                        <td>${ubicacion}</td>
                    </tr>`;
            }).join('');
        }

        const countEl = document.getElementById('viajes-count');
        if (countEl) countEl.textContent = `Mostrando ${visibles.length} de ${this.viajes.length} servicios`;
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
    },

    // ═══════════════ Hoteles ═══════════════
    hoteles: [],
    filtroHotel: 'TODOS',

    ETIQUETAS_HOTEL: {
        ACTIVO: { texto: 'Activo', clase: 'active' },
        EN_REVISION: { texto: 'En Revisión', clase: 'inactive' },
        SUSPENDIDO: { texto: 'Suspendido', clase: 'suspended' }
    },

    async loadHotelesData() {
        const tbody = document.getElementById('hoteles-tbody');
        if (!tbody) return;
        try {
            const response = await fetch('/api/hoteles');
            if (!response.ok) throw new Error('HTTP ' + response.status);
            this.hoteles = await response.json();
        } catch (e) {
            console.error(e);
            tbody.innerHTML = '<tr><td colspan="7" class="empty-row">No se pudo cargar la lista de hoteles.</td></tr>';
            return;
        }
        this.renderHotelesTable();
    },

    setFiltroHotel(pill) {
        document.querySelectorAll('#filtro-hotel .pill').forEach(p => p.classList.remove('active'));
        pill.classList.add('active');
        this.filtroHotel = pill.dataset.estado;
        this.renderHotelesTable();
    },

    renderHotelesTable() {
        const tbody = document.getElementById('hoteles-tbody');
        if (!tbody) return;
        const e = t => this.escapeHtml(t);
        const busqueda = (document.getElementById('buscar-hotel')?.value || '').trim().toLowerCase();
        const visibles = this.hoteles.filter(h =>
            (this.filtroHotel === 'TODOS' || h.estado === this.filtroHotel)
            && (!busqueda || `${h.nombre} ${h.direccion}`.toLowerCase().includes(busqueda)));

        tbody.innerHTML = visibles.length === 0
            ? `<tr><td colspan="7" class="empty-row">${this.hoteles.length === 0
                ? 'Aún no hay hoteles registrados.' : 'Ningún hotel coincide con el filtro.'}</td></tr>`
            : visibles.map(h => {
                const et = this.ETIQUETAS_HOTEL[h.estado] || { texto: h.estado, clase: '' };
                const accion = h.estado === 'SUSPENDIDO'
                    ? `<a href="#" class="action-link success" onclick="app.cambiarEstadoHotel(event, ${h.id}, 'ACTIVO')">Activar</a>`
                    : `<a href="#" class="action-link danger" onclick="app.cambiarEstadoHotel(event, ${h.id}, 'SUSPENDIDO')">Suspender</a>`;
                return `
                    <tr>
                        <td><b>${e(h.nombre)}</b></td>
                        <td>${e(h.direccion)}</td>
                        <td>${e(h.telefono)}${h.encargado ? `<br><small>${e(h.encargado)}</small>` : ''}</td>
                        <td>${'★'.repeat(h.estrellas)}</td>
                        <td><span class="badge ${et.clase}">${et.texto}</span></td>
                        <td>${h.viajes} servicio${h.viajes === 1 ? '' : 's'}</td>
                        <td>${accion}</td>
                    </tr>`;
            }).join('');

        const countEl = document.getElementById('hoteles-count');
        if (countEl) countEl.textContent = `Mostrando ${visibles.length} de ${this.hoteles.length} hoteles aliados`;
    },

    async cambiarEstadoHotel(event, id, estado) {
        if (event) event.preventDefault();
        try {
            const response = await fetch(`/api/hoteles/${id}/estado`, {
                method: 'PATCH',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ estado })
            });
            if (!response.ok) throw new Error('HTTP ' + response.status);
            const actualizado = await response.json();
            this.hoteles = this.hoteles.map(h => h.id === id ? actualizado : h);
            this.renderHotelesTable();
        } catch (e) {
            console.error(e);
        }
    },

    async submitHotel(event) {
        event.preventDefault();

        const errorEl = document.getElementById('form-hotel-error');
        const successEl = document.getElementById('form-hotel-success');
        const submitBtn = document.getElementById('btn-submit-hotel');

        errorEl.style.display = 'none';
        successEl.style.display = 'none';

        const payload = {
            nombre: document.getElementById('inp-hotel-nombre').value.trim(),
            estrellas: parseInt(document.getElementById('inp-hotel-estrellas').value, 10),
            direccion: document.getElementById('inp-hotel-direccion').value.trim(),
            telefono: document.getElementById('inp-hotel-telefono').value.trim(),
            encargado: document.getElementById('inp-hotel-encargado').value.trim(),
            correo: document.getElementById('inp-hotel-correo').value.trim()
        };

        submitBtn.disabled = true;
        submitBtn.textContent = 'Registrando...';

        try {
            const response = await fetch('/api/hoteles', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(payload)
            });
            if (!response.ok) {
                let msg = 'No se pudo registrar el hotel.';
                try { msg = (await response.json()).message || msg; } catch (e) { }
                throw new Error(msg);
            }
            successEl.textContent = '✓ Hotel registrado exitosamente.';
            successEl.style.display = 'block';
            document.getElementById('form-hotel').reset();
            await this.loadHotelesData();
            setTimeout(() => {
                document.getElementById('modal-hotel').classList.remove('show');
                successEl.style.display = 'none';
            }, 1200);
        } catch (e) {
            errorEl.textContent = e.message;
            errorEl.style.display = 'block';
        } finally {
            submitBtn.disabled = false;
            submitBtn.textContent = 'Registrar Hotel';
        }
    }
};

document.addEventListener('DOMContentLoaded', () => {
    app.init();
});
