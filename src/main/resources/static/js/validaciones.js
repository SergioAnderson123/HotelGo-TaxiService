/**
 * Validación de los datos del taxista en el navegador. Las reglas son las mismas del servidor
 * (ValidadorTaxista.java): el servidor siempre vuelve a validar, esto solo avisa antes de enviar.
 *
 * Uso:
 *   const campos = { nombres: 'reg-nombres', apellidos: 'reg-apellidos', ... };   // nombre de campo -> id del input
 *   HGValidar.enlazar(campos, () => HGValidar.leer(campos), { conPassword: true });
 *   const errores = HGValidar.validarTaxista(HGValidar.leer(campos), { conPassword: true });
 *   if (HGValidar.mostrar(campos, errores)) return;   // true si hay errores (ya marcados en pantalla)
 */
const HGValidar = (() => {
    const RE = {
        nombre: /^\p{L}[\p{L} '\-]{1,59}$/u,
        correo: /^[A-Za-z0-9._%+\-]+@[A-Za-z0-9\-]+(\.[A-Za-z0-9\-]+)*\.[A-Za-z]{2,}$/,
        telefono: /^\+?[0-9 ]{9,20}$/,
        placa: /^[A-Za-z0-9]{3}-[A-Za-z0-9]{3}$/,
        marcaModelo: /^[\p{L}0-9][\p{L}0-9 .\-]{0,59}$/u,
        color: /^\p{L}[\p{L} \-]{1,39}$/u,
        password: /^(?=.*[A-Za-z])(?=.*[0-9]).{8,72}$/
    };

    const DOCUMENTO = {
        DNI: { re: /^[0-9]{8}$/, max: 8, soloDigitos: true, ayuda: 'El DNI debe tener exactamente 8 dígitos', ejemplo: '72345678' },
        CARNET_EXTRANJERIA: { re: /^[A-Za-z0-9]{9,12}$/, max: 12, soloDigitos: false, ayuda: 'El carnet de extranjería debe tener entre 9 y 12 letras o números', ejemplo: '001234567' },
        PASAPORTE: { re: /^[A-Za-z0-9]{6,12}$/, max: 12, soloDigitos: false, ayuda: 'El pasaporte debe tener entre 6 y 12 letras o números', ejemplo: 'AB123456' }
    };

    const EDAD_MINIMA = 18;
    const EDAD_MAXIMA = 90;

    /** Fecha de hoy en Lima (AAAA-MM-DD), igual que el servidor. */
    function hoyLima() {
        return new Date().toLocaleDateString('en-CA', { timeZone: 'America/Lima' });
    }

    function edadEn(fechaNac, hoy) {
        const [ay, am, ad] = hoy.split('-').map(Number);
        const [by, bm, bd] = fechaNac.split('-').map(Number);
        let edad = ay - by;
        if (am < bm || (am === bm && ad < bd)) edad--;
        return edad;
    }

    const reglas = {
        nombres: v => RE.nombre.test(v) ? '' : 'Solo letras, espacios, apóstrofo o guion (2 a 60 caracteres)',
        apellidos: v => RE.nombre.test(v) ? '' : 'Solo letras, espacios, apóstrofo o guion (2 a 60 caracteres)',
        correoElectronico: v => !v ? 'El correo es obligatorio'
            : v.length > 150 ? 'El correo es demasiado largo'
            : RE.correo.test(v) ? '' : 'Escribe un correo válido, por ejemplo nombre@dominio.com',
        telefono: v => {
            if (!/^\+?[0-9 ]+$/.test(v)) return 'Solo números, espacios y un + inicial';
            const n = (v.match(/[0-9]/g) || []).length;
            return n >= 9 && n <= 15 ? '' : 'Debe tener entre 9 y 15 dígitos';
        },
        domicilio: v => v.length >= 5 && v.length <= 200 ? '' : 'Escribe la dirección completa (5 a 200 caracteres)',
        placaAuto: v => RE.placa.test(v) ? '' : 'La placa debe tener el formato ABC-123',
        marcaAuto: v => !v || RE.marcaModelo.test(v) ? '' : 'Solo letras, números, espacios, guion o punto',
        modeloAuto: v => !v || RE.marcaModelo.test(v) ? '' : 'Solo letras, números, espacios, guion o punto',
        colorAuto: v => !v || RE.color.test(v) ? '' : 'Solo letras (2 a 40 caracteres)'
    };

    /** Devuelve { campo: mensaje } solo con los campos que no pasan. */
    function validarTaxista(d, opciones = {}) {
        const e = {};
        const poner = (campo, msg) => { if (msg) e[campo] = msg; };
        const t = x => (x == null ? '' : String(x).trim());

        poner('nombres', t(d.nombres) ? reglas.nombres(t(d.nombres)) : 'Los nombres son obligatorios');
        poner('apellidos', t(d.apellidos) ? reglas.apellidos(t(d.apellidos)) : 'Los apellidos son obligatorios');

        const tipo = DOCUMENTO[d.tipoDocumento];
        if (!tipo) {
            e.tipoDocumento = 'Selecciona el tipo de documento';
        } else if (!t(d.numeroDocumento)) {
            e.numeroDocumento = 'El número de documento es obligatorio';
        } else if (!tipo.re.test(t(d.numeroDocumento))) {
            e.numeroDocumento = tipo.ayuda;
        }

        if (!d.fechaNacimiento) {
            e.fechaNacimiento = 'La fecha de nacimiento es obligatoria';
        } else {
            const hoy = hoyLima();
            if (d.fechaNacimiento >= hoy) e.fechaNacimiento = 'La fecha debe ser anterior a hoy';
            else if (edadEn(d.fechaNacimiento, hoy) < EDAD_MINIMA) e.fechaNacimiento = `El conductor debe ser mayor de ${EDAD_MINIMA} años`;
            else if (edadEn(d.fechaNacimiento, hoy) > EDAD_MAXIMA) e.fechaNacimiento = 'La fecha de nacimiento no es válida';
        }

        poner('correoElectronico', reglas.correoElectronico(t(d.correoElectronico)));
        poner('telefono', t(d.telefono) ? reglas.telefono(t(d.telefono)) : 'El teléfono es obligatorio');
        poner('domicilio', t(d.domicilio) ? reglas.domicilio(t(d.domicilio)) : 'El domicilio es obligatorio');
        poner('placaAuto', t(d.placaAuto) ? reglas.placaAuto(t(d.placaAuto)) : 'La placa es obligatoria');

        const vehiculoObligatorio = !!opciones.vehiculoObligatorio;
        ['marcaAuto', 'modeloAuto', 'colorAuto'].forEach(c => {
            const faltante = { marcaAuto: 'La marca del vehículo es obligatoria', modeloAuto: 'El modelo del vehículo es obligatorio', colorAuto: 'El color del vehículo es obligatorio' }[c];
            if (!t(d[c])) {
                if (vehiculoObligatorio) e[c] = faltante;
            } else {
                poner(c, reglas[c](t(d[c])));
            }
        });

        if (opciones.conPassword) {
            if (!d.password) e.password = 'La contraseña es obligatoria';
            else if (!RE.password.test(d.password)) e.password = 'Mínimo 8 caracteres, con al menos una letra y un número';
            if (!d.passwordConfirm) e.passwordConfirm = 'Confirma tu contraseña';
            else if (d.password !== d.passwordConfirm) e.passwordConfirm = 'Las contraseñas no coinciden';
        }
        return e;
    }

    function validarPassword(v) {
        return RE.password.test(v || '') ? '' : 'Mínimo 8 caracteres, con al menos una letra y un número';
    }

    // ───────────── Presentación ─────────────

    function mensajeDe(input) {
        let el = input.parentElement.querySelector(':scope > .field-error');
        if (!el) {
            el = document.createElement('small');
            el.className = 'field-error';
            el.setAttribute('role', 'alert');
            input.insertAdjacentElement('afterend', el);
        }
        return el;
    }

    function marcarCampo(input, mensaje) {
        if (!input) return;
        const el = mensajeDe(input);
        if (mensaje) {
            input.classList.add('invalid');
            input.setAttribute('aria-invalid', 'true');
            el.textContent = mensaje;
            el.style.display = 'block';
        } else {
            input.classList.remove('invalid');
            input.removeAttribute('aria-invalid');
            el.textContent = '';
            el.style.display = 'none';
        }
    }

    /** Marca los campos con error y limpia el resto. Devuelve true si hubo errores (y enfoca el primero). */
    function mostrar(campos, errores) {
        let primero = null;
        Object.entries(campos).forEach(([campo, id]) => {
            const input = document.getElementById(id);
            if (!input) return;
            marcarCampo(input, errores[campo] || '');
            if (errores[campo] && !primero) primero = input;
        });
        if (primero) {
            primero.scrollIntoView({ behavior: 'smooth', block: 'center' });
            primero.focus({ preventScroll: true });
        }
        return !!primero;
    }

    function limpiar(campos) {
        mostrar(campos, {});
    }

    function leer(campos) {
        const d = {};
        Object.entries(campos).forEach(([campo, id]) => {
            const el = document.getElementById(id);
            d[campo] = el ? el.value : '';
        });
        return d;
    }

    /** Ajusta la longitud, el teclado y el ejemplo del número de documento según el tipo elegido. */
    function ajustarDocumento(tipoEl, numEl) {
        const aplicar = () => {
            const cfg = DOCUMENTO[tipoEl.value];
            if (!cfg) return;
            numEl.maxLength = cfg.max;
            numEl.inputMode = cfg.soloDigitos ? 'numeric' : 'text';
            numEl.placeholder = 'Ej: ' + cfg.ejemplo;
            numEl.value = limpiarDocumento(numEl.value, cfg);
        };
        tipoEl.addEventListener('change', aplicar);
        numEl.addEventListener('input', () => {
            const cfg = DOCUMENTO[tipoEl.value];
            if (cfg) {
                const limpio = limpiarDocumento(numEl.value, cfg);
                if (limpio !== numEl.value) numEl.value = limpio;
            }
        });
        aplicar();
    }

    function limpiarDocumento(valor, cfg) {
        const base = cfg.soloDigitos ? valor.replace(/[^0-9]/g, '') : valor.replace(/[^A-Za-z0-9]/g, '');
        return base.slice(0, cfg.max);
    }

    /** La placa se escribe en mayúsculas y el guion se agrega solo (ABC123 -> ABC-123). */
    function formatearPlaca(input) {
        input.maxLength = 7;
        input.addEventListener('input', () => {
            const limpio = input.value.toUpperCase().replace(/[^A-Z0-9]/g, '').slice(0, 6);
            input.value = limpio.length > 3 ? limpio.slice(0, 3) + '-' + limpio.slice(3) : limpio;
        });
    }

    /** El teléfono solo admite dígitos, espacios y un + inicial. */
    function formatearTelefono(input) {
        input.maxLength = 20;
        input.inputMode = 'tel';
        input.addEventListener('input', () => {
            let v = input.value.replace(/[^0-9+ ]/g, '');
            v = v.replace(/(?!^)\+/g, '');
            input.value = v;
        });
    }

    /**
     * Prepara un formulario de taxista: límites de longitud, formatos y validación al salir de cada campo.
     * `campos` mapea nombre de campo -> id. `opciones` se pasa a validarTaxista.
     */
    function enlazar(campos, opciones = {}) {
        const el = c => document.getElementById(campos[c]);
        if (el('tipoDocumento') && el('numeroDocumento')) ajustarDocumento(el('tipoDocumento'), el('numeroDocumento'));
        if (el('placaAuto')) formatearPlaca(el('placaAuto'));
        if (el('telefono')) formatearTelefono(el('telefono'));
        [['nombres', 60], ['apellidos', 60], ['correoElectronico', 150], ['domicilio', 200],
            ['marcaAuto', 60], ['modeloAuto', 60], ['colorAuto', 40]].forEach(([c, max]) => {
            if (el(c)) el(c).maxLength = max;
        });
        if (el('password')) el('password').maxLength = 72;
        if (el('passwordConfirm')) el('passwordConfirm').maxLength = 72;
        if (el('fechaNacimiento')) {
            const hoy = hoyLima();
            const [y, m, d] = hoy.split('-').map(Number);
            el('fechaNacimiento').max = `${y - EDAD_MINIMA}-${String(m).padStart(2, '0')}-${String(d).padStart(2, '0')}`;
            el('fechaNacimiento').min = `${y - EDAD_MAXIMA}-${String(m).padStart(2, '0')}-${String(d).padStart(2, '0')}`;
        }

        Object.entries(campos).forEach(([campo, id]) => {
            const input = document.getElementById(id);
            if (!input) return;
            const revisar = () => {
                const errores = validarTaxista(leer(campos), opciones);
                marcarCampo(input, errores[campo] || '');
                // Si cambia la contraseña, vuelve a comparar con su confirmación
                if (campo === 'password' && campos.passwordConfirm && document.getElementById(campos.passwordConfirm).value) {
                    marcarCampo(document.getElementById(campos.passwordConfirm), errores.passwordConfirm || '');
                }
            };
            input.addEventListener('blur', revisar);
            input.addEventListener('change', revisar);
            input.addEventListener('input', () => { if (input.classList.contains('invalid')) revisar(); });
        });
    }

    /** Genera una contraseña temporal legible de 10 caracteres (letras y números sin ambigüedad). */
    function generarPassword() {
        const mayus = 'ABCDEFGHJKLMNPQRSTUVWXYZ', minus = 'abcdefghjkmnpqrstuvwxyz', nums = '23456789';
        const todo = mayus + minus + nums;
        const azar = n => { const a = new Uint32Array(1); crypto.getRandomValues(a); return a[0] % n; };
        const c = [mayus[azar(mayus.length)], minus[azar(minus.length)], nums[azar(nums.length)]];
        while (c.length < 10) c.push(todo[azar(todo.length)]);
        for (let i = c.length - 1; i > 0; i--) { const j = azar(i + 1); [c[i], c[j]] = [c[j], c[i]]; }
        return c.join('');
    }

    return { validarTaxista, validarPassword, mostrar, limpiar, leer, enlazar, marcarCampo, generarPassword, DOCUMENTO };
})();
