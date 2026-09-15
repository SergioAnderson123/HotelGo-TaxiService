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

    async loadConductoresData() {
        try {
            const response = await fetch('/api/taxistas');
            const data = await response.json();
            const tbody = document.getElementById('conductores-tbody');
            if (!tbody) return;
            
            tbody.innerHTML = '';
            
            if (data.length === 0) {
                // Mock some data if empty to match design
                const mockDrivers = [
                    { id: 1, nombres: 'Carlos', apellidos: 'Quispe', vehiculo: 'Toyota Yaris Blanco', placaAuto: 'ABC-123', estado: 'HABILITADO', valoracionPromedio: 4.9, viajes: 127 },
                    { id: 2, nombres: 'Miguel', apellidos: 'Torres', vehiculo: 'Hyundai Accent Gris', placaAuto: 'DEF-456', estado: 'HABILITADO', valoracionPromedio: 4.7, viajes: 89 },
                    { id: 3, nombres: 'José', apellidos: 'Mamani', vehiculo: 'Kia Rio Negro', placaAuto: 'GHI-789', estado: 'DESHABILITADO', valoracionPromedio: 4.6, viajes: 203 },
                    { id: 4, nombres: 'Pedro', apellidos: 'Vargas', vehiculo: 'Suzuki Swift Rojo', placaAuto: 'JKL-012', estado: 'HABILITADO', valoracionPromedio: 4.8, viajes: 156 },
                    { id: 5, nombres: 'Rosa', apellidos: 'Chávez', vehiculo: 'Toyota Corolla Blanco', placaAuto: 'MNO-345', estado: 'PENDIENTE', valoracionPromedio: 3.9, viajes: 45 },
                ];
                this.renderDriversTable(mockDrivers);
            } else {
                this.renderDriversTable(data);
            }
        } catch (e) {
            console.error(e);
        }
    },
    
    renderDriversTable(drivers) {
        const tbody = document.getElementById('conductores-tbody');
        if(!tbody) return;
        
        let html = '';
        drivers.forEach(d => {
            let estadoClass = 'active';
            let estadoText = 'Activo';
            if(d.estado === 'DESHABILITADO') { estadoClass = 'inactive'; estadoText = 'Inactivo'; }
            if(d.estado === 'PENDIENTE') { estadoClass = 'suspended'; estadoText = 'Suspendido/Pendiente'; }
            
            // Generate some random avatar since the backend doesn't store a real one for mock
            const avatarId = 10 + (d.id % 50);
            
            html += `
                <tr>
                    <td>
                        <div class="driver-info">
                            <img src="https://i.pravatar.cc/150?img=${avatarId}" alt="Foto">
                            ${d.nombres} ${d.apellidos}
                        </div>
                    </td>
                    <td>${d.vehiculo || 'Auto Estandar'}</td>
                    <td><b>${d.placaAuto}</b></td>
                    <td><span class="badge ${estadoClass}">${estadoText}</span></td>
                    <td>${d.valoracionPromedio ? d.valoracionPromedio.toFixed(1) + '★' : 'Nuevo'}</td>
                    <td>${d.viajes || 0} viajes</td>
                    <td>
                        <a href="#" class="action-link">Editar</a>
                        <a href="#" class="action-link danger">Suspender</a>
                    </td>
                </tr>
            `;
        });
        tbody.innerHTML = html;
    },

    async loadViajesData() {
        try {
            const response = await fetch('/api/viajes');
            const data = await response.json();
            const tbody = document.getElementById('viajes-tbody');
            if (!tbody) return;
            
            if (data.length === 0) {
                // Mock to match design
                const mockViajes = [
                    { id: '#V-1024', fecha: '15 Oct, 08:30', conductor: 'Carlos Quispe', pasajero: 'Rodrigo Huamán', origen: 'Aeropuerto Cusco', destino: 'Kuntur Wasi', distanciaKm: 6.5, duracionMinutos: 22, tarifa: 30, estado: 'COMPLETADO' },
                    { id: '#V-1023', fecha: '15 Oct, 09:15', conductor: 'Miguel Torres', pasajero: 'Ana Castillo', origen: 'Plaza de Armas', destino: 'Casa Andina', distanciaKm: 3.2, duracionMinutos: 12, tarifa: 18, estado: 'EN_CURSO' },
                    { id: '#V-1022', fecha: '15 Oct, 10:02', conductor: 'José Mamani', pasajero: 'Luis Paredes', origen: 'Terminal Terrestre', destino: 'Palacio del Inka', distanciaKm: 4.8, duracionMinutos: 18, tarifa: 25, estado: 'COMPLETADO' },
                    { id: '#V-1021', fecha: '15 Oct, 11:20', conductor: 'Pedro Vargas', pasajero: 'María Gutiérrez', origen: 'San Blas', destino: 'Hotel Los Apus', distanciaKm: 2.1, duracionMinutos: 10, tarifa: 15, estado: 'CANCELADO' },
                ];
                this.renderViajesTable(mockViajes);
            } else {
                this.renderViajesTable(data);
            }
        } catch (e) {
            console.error(e);
        }
    },

    renderViajesTable(viajes) {
        const tbody = document.getElementById('viajes-tbody');
        if(!tbody) return;
        
        let html = '';
        viajes.forEach(v => {
            let estadoClass = v.estado.toLowerCase().replace('_', '-');
            let estadoText = v.estado.charAt(0) + v.estado.slice(1).toLowerCase().replace('_', ' ');
            
            html += `
                <tr>
                    <td><b>${v.id}</b></td>
                    <td>${v.fecha}</td>
                    <td><b>${v.conductorNombres || v.conductor}</b></td>
                    <td>${v.pasajero}</td>
                    <td>${v.origen} → ${v.destino}</td>
                    <td>${v.distanciaKm} km</td>
                    <td>${v.duracionMinutos} min</td>
                    <td><b>S/ ${v.tarifa}</b></td>
                    <td><span class="badge ${estadoClass}">${estadoText}</span></td>
                </tr>
            `;
        });
        tbody.innerHTML = html;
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

