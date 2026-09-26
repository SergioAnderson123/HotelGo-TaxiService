const app = {
    init() {
        // Detect current page based on URL or elements and load data
        if (document.getElementById('dashboard-content')) {
            this.loadDashboardData();
        } else if (document.getElementById('conductores-content')) {
            this.loadConductoresData();
        } else if (document.getElementById('viajes-content')) {
            this.loadViajesData();
        } else if (document.getElementById('configuracion-content')) {
            this.loadConfiguracionData();
        } else if (document.getElementById('hoteles-content')) {
            this.loadHotelesData();
        }
    },

    async loadDashboardData() {
        // Normally we would fetch aggregate data, for now we will mock it to match the design
        const dashboardHTML = document.getElementById('dashboard-content');
        if (dashboardHTML) {
            // we can trigger some micro-animations here
        }
    },

    // ═══════════════ Conductores ═══════════════
    drivers: [],
    filtroEstado: 'TODOS',
    cambioPendiente: null,

    // Acciones del Superadmin según el estado actual del taxista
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
        this.renderDriversTable();
    },

    setFiltroEstado(pill) {
        document.querySelectorAll('#filtro-estado .pill').forEach(p => p.classList.remove('active'));
        pill.classList.add('active');
        this.filtroEstado = pill.dataset.estado;
        this.renderDriversTable();
    },

    escapeHtml(texto) {
        return String(texto ?? '').replace(/[&<>"']/g, c =>
            ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]);
    },

    avatarHtml(d) {
        const iniciales = ((d.nombres || '?')[0] + (d.apellidos || '')[0]).toUpperCase();
        const fallback = `<span class="avatar-initials">${this.escapeHtml(iniciales)}</span>`;
        if (!d.fotoUrl) return fallback;
        // Si la foto no carga, se reemplaza por las iniciales
        return `<img src="${this.escapeHtml(d.fotoUrl)}" alt="Foto"
                     onerror="this.outerHTML='${fallback.replace(/"/g, '&quot;')}'">`;
    },

    renderDriversTable() {
        const tbody = document.getElementById('conductores-tbody');
        if (!tbody) return;

        const busqueda = (document.getElementById('buscar-conductor')?.value || '').trim().toLowerCase();
        const visibles = this.drivers.filter(d => {
            const pasaEstado = this.filtroEstado === 'TODOS' || d.estado === this.filtroEstado;
            const texto = `${d.nombres} ${d.apellidos} ${d.placaAuto}`.toLowerCase();
            return pasaEstado && (!busqueda || texto.includes(busqueda));
        });

        if (visibles.length === 0) {
            tbody.innerHTML = `<tr><td colspan="7" class="empty-row">${this.drivers.length === 0
                ? 'Aún no hay conductores registrados.'
                : 'Ningún conductor coincide con el filtro.'}</td></tr>`;
        } else {
            tbody.innerHTML = visibles.map(d => {
                const etiqueta = this.ETIQUETAS_ESTADO[d.estado] || { texto: d.estado, clase: '' };
                const acciones = (this.ACCIONES_ESTADO[d.estado] || []).map(a =>
                    `<a href="#" class="action-link ${a.clase}"
                        onclick="app.pedirCambioEstado(event, ${d.id}, '${a.estado}')">${a.texto}</a>`).join('');
                return `
                    <tr>
                        <td>
                            <div class="driver-info">
                                ${this.avatarHtml(d)}
                                ${this.escapeHtml(d.nombres)} ${this.escapeHtml(d.apellidos)}
                            </div>
                        </td>
                        <td>${this.escapeHtml(d.vehiculo || '—')}</td>
                        <td><b>${this.escapeHtml(d.placaAuto)}</b></td>
                        <td><span class="badge ${etiqueta.clase}">${etiqueta.texto}</span></td>
                        <td>${d.valoracionPromedio ? d.valoracionPromedio.toFixed(1) + '★' : 'Nuevo'}</td>
                        <td>${d.viajes || 0} viajes</td>
                        <td>${acciones}</td>
                    </tr>`;
            }).join('');
        }

        const pendientes = this.drivers.filter(d => d.estado === 'PENDIENTE').length;
        const pendientesEl = document.getElementById('pendientes-count');
        if (pendientesEl) pendientesEl.textContent = pendientes > 0 ? pendientes : '';
        const countEl = document.getElementById('conductores-count');
        if (countEl) countEl.textContent = `Mostrando ${visibles.length} de ${this.drivers.length} conductores`
            + (pendientes > 0 ? ` · ${pendientes} pendiente${pendientes === 1 ? '' : 's'} de aprobación` : '');
    },

    pedirCambioEstado(event, id, nuevoEstado) {
        event.preventDefault();
        const d = this.drivers.find(x => x.id === id);
        if (!d) return;
        const nombre = `${d.nombres} ${d.apellidos}`;
        const textos = {
            HABILITADO: d.estado === 'PENDIENTE'
                ? ['Aprobar conductor', `¿Aprobar a ${nombre} (placa ${d.placaAuto})? Podrá aceptar pedidos de taxi desde la app móvil.`, 'Aprobar']
                : ['Habilitar conductor', `¿Volver a habilitar a ${nombre}? Podrá aceptar pedidos de taxi nuevamente.`, 'Habilitar'],
            DESHABILITADO: d.estado === 'PENDIENTE'
                ? ['Rechazar solicitud', `¿Rechazar el registro de ${nombre}? No podrá prestar servicios.`, 'Rechazar']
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
                try { msg = (await response.json()).message || msg; } catch (e) { /* mensaje por defecto */ }
                throw new Error(msg);
            }
            const actualizado = await response.json();
            this.drivers = this.drivers.map(d => d.id === id ? { ...d, ...actualizado } : d);
            this.cerrarModalEstado();
            this.renderDriversTable();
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

        // La ubicación del taxista cambia durante el servicio: se refresca sola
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

    async loadConfiguracionData() {
        try {
            const response = await fetch('/api/configuracion');
            if (!response.ok) return;
            const data = await response.json();
            
            document.getElementById('tarifaBase').value = data.tarifaBase;
            document.getElementById('costoKm').value = data.costoPorKilometro;
            document.getElementById('costoMin').value = data.costoPorMinuto;
            document.getElementById('tarifaMin').value = data.tarifaMinima;
            document.getElementById('recargoNoc').value = data.recargoNocturnoPorcentaje;
            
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

    // ═══════════════ Agregar Conductor ═══════════════
    async submitConductor(event) {
        event.preventDefault();

        const errorEl = document.getElementById('form-error');
        const successEl = document.getElementById('form-success');
        const submitBtn = document.getElementById('btn-submit-conductor');
        
        // Ocultar mensajes previos
        errorEl.style.display = 'none';
        successEl.style.display = 'none';

        // Recoger datos del formulario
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
        };

        // Deshabilitar botón mientras se envía
        submitBtn.disabled = true;
        submitBtn.textContent = 'Registrando...';

        try {
            const response = await fetch('/api/taxistas', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(payload)
            });

            if (!response.ok) {
                let errorMsg = 'Error al registrar el conductor.';
                try {
                    const errorData = await response.json();
                    if (errorData.message) errorMsg = errorData.message;
                    else if (errorData.error) errorMsg = errorData.error;
                    // Handle validation errors
                    if (errorData.errors) {
                        errorMsg = Object.values(errorData.errors).join(', ');
                    }
                } catch (e) { /* Usar mensaje por defecto */ }
                throw new Error(errorMsg);
            }

            // Éxito
            successEl.textContent = '✓ Conductor registrado exitosamente. Estado: PENDIENTE de aprobación.';
            successEl.style.display = 'block';

            // Limpiar formulario
            document.getElementById('form-conductor').reset();

            // Refrescar la tabla de conductores
            await this.loadConductoresData();

            // Cerrar el modal después de 1.5 segundos
            setTimeout(() => {
                document.getElementById('modal-conductor').classList.remove('show');
                successEl.style.display = 'none';
            }, 1500);

        } catch (error) {
            errorEl.textContent = error.message;
            errorEl.style.display = 'block';
        } finally {
            submitBtn.disabled = false;
            submitBtn.textContent = 'Registrar Conductor';
        }
    },
    // ═══════════════ Hoteles ═══════════════
    async loadHotelesData() {
        const tbody = document.getElementById('hoteles-tbody');
        if (!tbody) return;

        // Mock data since there's no backend API for hotels yet
        const mockHoteles = [
            { nombre: 'Casa Andina Premium', direccion: 'Plazoleta Limacpampa Chico', contacto: '084 223344', estrellas: 5, estado: 'Activo', viajes: 145 },
            { nombre: 'Hotel Los Apus', direccion: 'Calle Carmen Alto', contacto: '084 556677', estrellas: 4, estado: 'Activo', viajes: 89 },
            { nombre: 'Palacio del Inka', direccion: 'Santo Domingo 259', contacto: '084 889900', estrellas: 5, estado: 'En Revisión', viajes: 0 }
        ];

        let html = '';
        mockHoteles.forEach(h => {
            let estadoClass = h.estado === 'Activo' ? 'active' : 'inactive';
            html += `
                <tr>
                    <td><b>${h.nombre}</b></td>
                    <td>${h.direccion}</td>
                    <td>${h.contacto}</td>
                    <td>${'★'.repeat(h.estrellas)}</td>
                    <td><span class="badge ${estadoClass}">${h.estado}</span></td>
                    <td>${h.viajes} viajes</td>
                    <td>
                        <a href="#" class="action-link">Editar</a>
                        <a href="#" class="action-link danger">Suspender</a>
                    </td>
                </tr>
            `;
        });
        tbody.innerHTML = html;
        document.getElementById('hoteles-count').textContent = `Mostrando ${mockHoteles.length} hoteles aliados`;
    },

    submitHotel(event) {
        event.preventDefault();
        
        const errorEl = document.getElementById('form-hotel-error');
        const successEl = document.getElementById('form-hotel-success');
        const submitBtn = document.getElementById('btn-submit-hotel');
        
        errorEl.style.display = 'none';
        successEl.style.display = 'none';
        
        submitBtn.disabled = true;
        submitBtn.textContent = 'Registrando...';

        // Simulate API call delay
        setTimeout(() => {
            successEl.textContent = '✓ Hotel registrado exitosamente.';
            successEl.style.display = 'block';
            document.getElementById('form-hotel').reset();
            
            setTimeout(() => {
                document.getElementById('modal-hotel').classList.remove('show');
                successEl.style.display = 'none';
                submitBtn.disabled = false;
                submitBtn.textContent = 'Registrar Hotel';
                // Reload mock data here if needed
            }, 1500);
        }, 800);
    }
};

document.addEventListener('DOMContentLoaded', () => {
    app.init();
});

