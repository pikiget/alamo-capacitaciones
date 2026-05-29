// ==================== CONFIGURACIÓN DE COLORES ====================
const COLORS = {
    purple: '#210672',
    lightBlue: '#BBDEFB',
    orange: '#FF8F00',
    lavender: '#AD7FE6',
    red: '#DC3545',
    yellow: '#FFC107',
    success: '#28A745'
};

// ==================== VARIABLES GLOBALES ====================
let chartTendencia = null;
let chartMatriculadosMes = null;
let chartMatriculadosCampania = null;
let chartEstatusAcademicoCurso = null;
let charts = {}; // Para gráficos del bloque 2

// ==================== INICIALIZACIÓN ====================
document.addEventListener('DOMContentLoaded', function() {
    cargarFiltros();
    cargarDatosBloque1();
    cargarDatosBloque2();
    
    // Event Listeners Bloque 1
    document.getElementById('btnAplicarFiltros1').addEventListener('click', cargarDatosBloque1);
    document.getElementById('btnLimpiarFiltros1').addEventListener('click', limpiarFiltrosBloque1);
    
    // Event Listeners Bloque 2
    document.getElementById('btnAplicarFiltros2').addEventListener('click', cargarDatosBloque2);
    document.getElementById('btnLimpiarFiltros2').addEventListener('click', limpiarFiltrosBloque2);
    
    // Event listener para tabs de sesiones
    document.querySelectorAll('[data-bs-toggle="tab"]').forEach(tab => {
        tab.addEventListener('shown.bs.tab', function (event) {
            const sesionNum = event.target.id.replace('sesion', '').replace('-tab', '');
            cargarDatosSesion(parseInt(sesionNum));
        });
    });
});

// ==================== CARGAR FILTROS (AMBOS BLOQUES) ====================
async function cargarFiltros() {
    try {
        // Cargar Campañas
        const responseCampanias = await fetch('/dashboard/api/campanias');
        const campanias = await responseCampanias.json();
        
        // Bloque 1
        const selectCampania1 = document.getElementById('filtroCampania1');
        campanias.forEach(campania => {
            const option = document.createElement('option');
            option.value = campania.idCampania;
            option.textContent = `${campania.codigoCampania} - ${campania.anio}`;
            selectCampania1.appendChild(option);
        });
        
        // Bloque 2
        const selectCampania2 = document.getElementById('filtroCampania2');
        campanias.forEach(campania => {
            const option = document.createElement('option');
            option.value = campania.idCampania;
            option.textContent = `${campania.codigoCampania} - ${campania.anio}`;
            selectCampania2.appendChild(option);
        });

        // Cargar Años
        const responseAnios = await fetch('/dashboard/api/anios');
        const anios = await responseAnios.json();
        const selectAnio1 = document.getElementById('filtroAnio1');
        anios.forEach(anio => {
            const option = document.createElement('option');
            option.value = anio;
            option.textContent = anio;
            selectAnio1.appendChild(option);
        });

        // Cargar Cursos
        const responseCursos = await fetch('/dashboard/api/cursos');
        const cursos = await responseCursos.json();
        
        // Bloque 1
        const selectCurso1 = document.getElementById('filtroCurso1');
        cursos.forEach(curso => {
            const option = document.createElement('option');
            option.value = curso.idCurso;
            option.textContent = curso.nombreCurso;
            selectCurso1.appendChild(option);
        });
        
        // Bloque 2
        const selectCurso2 = document.getElementById('filtroCurso2');
        cursos.forEach(curso => {
            const option = document.createElement('option');
            option.value = curso.idCurso;
            option.textContent = curso.nombreCurso;
            selectCurso2.appendChild(option);
        });
    } catch (error) {
        console.error('Error al cargar filtros:', error);
    }
}

// ==================== BLOQUE 1: OBTENER PARÁMETROS ====================
function obtenerParametrosFiltrosBloque1() {
    const params = new URLSearchParams();
    
    const campania = document.getElementById('filtroCampania1').value;
    const anio = document.getElementById('filtroAnio1').value;
    const mes = document.getElementById('filtroMes1').value;
    const curso = document.getElementById('filtroCurso1').value;
    
    if (campania) params.append('idCampania', campania);
    if (anio) params.append('anio', anio);
    if (mes) params.append('mes', mes);
    if (curso) params.append('idCurso', curso);
    
    return params.toString();
}

// ==================== BLOQUE 1: LIMPIAR FILTROS ====================
function limpiarFiltrosBloque1() {
    document.getElementById('filtroCampania1').value = '';
    document.getElementById('filtroAnio1').value = '';
    document.getElementById('filtroMes1').value = '';
    document.getElementById('filtroCurso1').value = '';
    cargarDatosBloque1();
}

// ==================== BLOQUE 1: CARGAR TODOS LOS DATOS ====================
async function cargarDatosBloque1() {
    const params = obtenerParametrosFiltrosBloque1();
    
    try {
        await Promise.all([
            cargarKpisBloque1(params),
            cargarTendenciaCursos(params),
            cargarMatriculadosPorMes(params),
            cargarMatriculadosPorCampania(params),
            cargarEstatusAcademicoPorCurso(params)
        ]);
    } catch (error) {
        console.error('Error al cargar datos bloque 1:', error);
    }
}

// ==================== BLOQUE 1: CARGAR KPIs ====================
async function cargarKpisBloque1(params) {
    try {
        const response = await fetch(`/dashboard/api/kpis-generales?${params}`);
        const data = await response.json();
        
        document.getElementById('kpiMatriculados').textContent = formatNumber(data.totalMatriculados);
        document.getElementById('kpiAprobados').textContent = formatNumber(data.totalAprobados);
        document.getElementById('kpiDesaprobados').textContent = formatNumber(data.totalDesaprobados);
        document.getElementById('kpiCursos1').textContent = formatNumber(data.totalCursos);
    } catch (error) {
        console.error('Error al cargar KPIs bloque 1:', error);
    }
}

// ==================== BLOQUE 1: TENDENCIA DE CURSOS ====================
async function cargarTendenciaCursos(params) {
    try {
        const response = await fetch(`/dashboard/api/tendencia-cursos?${params}`);
        const data = await response.json();
        
        const ctx = document.getElementById('chartTendenciaCursos').getContext('2d');
        
        if (chartTendencia) {
            chartTendencia.destroy();
        }
        
        const cursos = [...new Set(data.map(item => item.nombreCurso))];
        const datasets = cursos.map((curso, index) => {
            const datosCurso = data.filter(item => item.nombreCurso === curso);
            return {
                label: curso,
                data: datosCurso.map(item => item.totalMatriculados),
                backgroundColor: obtenerColorPorIndice(index),
                borderColor: obtenerColorPorIndice(index),
                borderWidth: 2
            };
        });
        
        chartTendencia = new Chart(ctx, {
            type: 'bar',
            data: {
                labels: [...new Set(data.map(item => `${getMesNombre(item.mes)} ${item.anio}`))],
                datasets: datasets
            },
            options: {
                responsive: true,
                maintainAspectRatio: true,
                plugins: {
                    legend: {
                        position: 'top',
                        labels: { font: { size: 12, weight: 'bold' } }
                    }
                },
                scales: {
                    y: { beginAtZero: true, ticks: { font: { size: 11 } } },
                    x: { ticks: { font: { size: 11 } } }
                }
            }
        });
    } catch (error) {
        console.error('Error al cargar tendencia de cursos:', error);
    }
}

// ==================== BLOQUE 1: MATRICULADOS POR MES ====================
async function cargarMatriculadosPorMes(params) {
    try {
        const response = await fetch(`/dashboard/api/matriculados-por-mes?${params}`);
        const data = await response.json();
        
        const ctx = document.getElementById('chartMatriculadosMes').getContext('2d');
        
        if (chartMatriculadosMes) {
            chartMatriculadosMes.destroy();
        }
        
        chartMatriculadosMes = new Chart(ctx, {
            type: 'bar',
            data: {
                labels: data.map(item => item.periodo),
                datasets: [{
                    label: 'Matriculados',
                    data: data.map(item => item.totalMatriculados),
                    backgroundColor: COLORS.lightBlue,
                    borderColor: COLORS.purple,
                    borderWidth: 2
                }]
            },
            options: {
                responsive: true,
                maintainAspectRatio: true,
                plugins: { legend: { display: false } },
                scales: {
                    y: { beginAtZero: true, ticks: { font: { size: 11 } } },
                    x: { ticks: { font: { size: 11 } } }
                }
            }
        });
    } catch (error) {
        console.error('Error al cargar matriculados por mes:', error);
    }
}

// ==================== BLOQUE 1: MATRICULADOS POR CAMPAÑA ====================
async function cargarMatriculadosPorCampania(params) {
    try {
        const response = await fetch(`/dashboard/api/matriculados-por-campania?${params}`);
        const data = await response.json();
        
        const ctx = document.getElementById('chartMatriculadosCampania').getContext('2d');
        
        if (chartMatriculadosCampania) {
            chartMatriculadosCampania.destroy();
        }
        
        chartMatriculadosCampania = new Chart(ctx, {
            type: 'bar',
            data: {
                labels: data.map(item => `${item.codigoCampania} ${item.anio}`),
                datasets: [{
                    label: 'Matriculados',
                    data: data.map(item => item.totalMatriculados),
                    backgroundColor: COLORS.lavender,
                    borderColor: COLORS.purple,
                    borderWidth: 2
                }]
            },
            options: {
                responsive: true,
                maintainAspectRatio: true,
                plugins: { legend: { display: false } },
                scales: {
                    y: { beginAtZero: true, ticks: { font: { size: 11 } } },
                    x: { ticks: { font: { size: 11 } } }
                }
            }
        });
    } catch (error) {
        console.error('Error al cargar matriculados por campaña:', error);
    }
}

// ==================== BLOQUE 1: ESTATUS ACADÉMICO POR CURSO ====================
async function cargarEstatusAcademicoPorCurso(params) {
    try {
        const response = await fetch(`/dashboard/api/estatus-academico-por-curso?${params}`);
        const data = await response.json();
        
        const ctx = document.getElementById('chartEstatusAcademicoCurso').getContext('2d');
        
        if (chartEstatusAcademicoCurso) {
            chartEstatusAcademicoCurso.destroy();
        }
        
        chartEstatusAcademicoCurso = new Chart(ctx, {
            type: 'bar',
            data: {
                labels: data.map(item => item.nombreCurso),
                datasets: [
                    {
                        label: 'Aprobados',
                        data: data.map(item => item.totalAprobados),
                        backgroundColor: COLORS.purple,
                        borderColor: COLORS.purple,
                        borderWidth: 2
                    },
                    {
                        label: 'Desaprobados',
                        data: data.map(item => item.totalDesaprobados),
                        backgroundColor: COLORS.orange,
                        borderColor: COLORS.orange,
                        borderWidth: 2
                    }
                ]
            },
            options: {
                responsive: true,
                maintainAspectRatio: true,
                plugins: {
                    legend: {
                        position: 'top',
                        labels: { font: { size: 12, weight: 'bold' } }
                    }
                },
                scales: {
                    y: { beginAtZero: true, ticks: { font: { size: 11 } } },
                    x: { ticks: { font: { size: 11 } } }
                }
            }
        });
    } catch (error) {
        console.error('Error al cargar estatus académico por curso:', error);
    }
}

// ==================== BLOQUE 2: OBTENER PARÁMETROS ====================
function obtenerParametrosFiltrosBloque2() {
    const params = new URLSearchParams();
    
    const curso = document.getElementById('filtroCurso2').value;
    const campania = document.getElementById('filtroCampania2').value;
    const mes = document.getElementById('filtroMes2').value;
    const dpi = document.getElementById('filtroDpi').value;
    
    if (curso) params.append('idCurso', curso);
    if (campania) params.append('idCampania', campania);
    if (mes) params.append('mes', mes);
    if (dpi) params.append('dpi', dpi);
    
    return params.toString();
}

// ==================== BLOQUE 2: LIMPIAR FILTROS ====================
function limpiarFiltrosBloque2() {
    document.getElementById('filtroCurso2').value = '';
    document.getElementById('filtroCampania2').value = '';
    document.getElementById('filtroMes2').value = '';
    document.getElementById('filtroDpi').value = '';
    cargarDatosBloque2();
}

// ==================== BLOQUE 2: CARGAR TODOS LOS DATOS ====================
async function cargarDatosBloque2() {
    const params = obtenerParametrosFiltrosBloque2();
    
    try {
        await Promise.all([
            cargarKpisBloque2(params),
            cargarEstatusAcademicoDetallado(params),
            cargarResumenDpi(params),
            cargarNotasExamen(params),
            cargarEvolucionDpi(params),
            cargarFaltasMes(params),
            cargarLlamadasMes(params)
        ]);
        
        cargarDatosSesion(1);
    } catch (error) {
        console.error('Error al cargar datos bloque 2:', error);
    }
}

// ==================== BLOQUE 2: CARGAR KPIs ====================
async function cargarKpisBloque2(params) {
    try {
        const response = await fetch(`/dashboard/api/kpis-rendimiento?${params}`);
        const data = await response.json();
        
        document.getElementById('kpiAlumnos').textContent = formatNumber(data.totalAlumnos);
        document.getElementById('kpiLlamadas').textContent = formatNumber(data.totalLlamadas);
        document.getElementById('kpiCampanias').textContent = formatNumber(data.totalCampanias);
        document.getElementById('kpiCursos2').textContent = formatNumber(data.totalCursos);
    } catch (error) {
        console.error('Error al cargar KPIs bloque 2:', error);
    }
}

// ==================== BLOQUE 2: ESTATUS ACADÉMICO DETALLADO ====================
async function cargarEstatusAcademicoDetallado(params) {
    try {
        const response = await fetch(`/dashboard/api/estatus-academico-detallado?${params}`);
        const data = await response.json();
        
        const ctx = document.getElementById('chartEstatusAcademico').getContext('2d');
        
        if (charts.estatusAcademico) {
            charts.estatusAcademico.destroy();
        }
        
        charts.estatusAcademico = new Chart(ctx, {
            type: 'pie',
            data: {
                labels: ['Aprobados', 'Desaprobados', 'Desaprobados DPI'],
                datasets: [{
                    data: [data.totalAprobados, data.totalDesaprobados, data.totalDesaprobadosDpi],
                    backgroundColor: [COLORS.success, COLORS.orange, COLORS.red],
                    borderWidth: 2,
                    borderColor: '#fff'
                }]
            },
            options: {
                responsive: true,
                maintainAspectRatio: true,
                plugins: {
                    legend: {
                        position: 'bottom',
                        labels: { font: { size: 11, weight: 'bold' }, padding: 15 }
                    }
                }
            }
        });
    } catch (error) {
        console.error('Error al cargar estatus académico detallado:', error);
    }
}

// ==================== BLOQUE 2: RESUMEN DPI ====================
async function cargarResumenDpi(params) {
    try {
        const response = await fetch(`/dashboard/api/resumen-dpi?${params}`);
        const data = await response.json();
        
        const ctx = document.getElementById('chartResumenDpi').getContext('2d');
        
        if (charts.resumenDpi) {
            charts.resumenDpi.destroy();
        }
        
        charts.resumenDpi = new Chart(ctx, {
            type: 'doughnut',
            data: {
                labels: data.map(item => item.categoriaDpi),
                datasets: [{
                    data: data.map(item => item.totalAlumnos),
                    backgroundColor: [COLORS.red, COLORS.success, COLORS.lightBlue],
                    borderWidth: 2,
                    borderColor: '#fff'
                }]
            },
            options: {
                responsive: true,
                maintainAspectRatio: true,
                plugins: {
                    legend: {
                        position: 'bottom',
                        labels: { font: { size: 11, weight: 'bold' }, padding: 15 }
                    }
                }
            }
        });
    } catch (error) {
        console.error('Error al cargar resumen DPI:', error);
    }
}

// ==================== BLOQUE 2: NOTAS EXAMEN FINAL ====================
async function cargarNotasExamen(params) {
    try {
        const response = await fetch(`/dashboard/api/notas-examen-final?${params}`);
        const data = await response.json();
        
        const ctx = document.getElementById('chartNotasExamen').getContext('2d');
        
        if (charts.notasExamen) {
            charts.notasExamen.destroy();
        }
        
        charts.notasExamen = new Chart(ctx, {
            type: 'pie',
            data: {
                labels: data.map(item => item.categoriaNota),
                datasets: [{
                    data: data.map(item => item.totalAlumnos),
                    backgroundColor: [COLORS.purple, COLORS.success, COLORS.yellow, COLORS.red],
                    borderWidth: 2,
                    borderColor: '#fff'
                }]
            },
            options: {
                responsive: true,
                maintainAspectRatio: true,
                plugins: {
                    legend: {
                        position: 'bottom',
                        labels: { font: { size: 10, weight: 'bold' }, padding: 10 }
                    }
                }
            }
        });
    } catch (error) {
        console.error('Error al cargar notas examen:', error);
    }
}

// ==================== BLOQUE 2: EVOLUCIÓN DPI ====================
async function cargarEvolucionDpi(params) {
    try {
        const response = await fetch(`/dashboard/api/evolucion-dpi-por-mes?${params}`);
        const data = await response.json();
        
        const ctx = document.getElementById('chartEvolucionDpi').getContext('2d');
        
        if (charts.evolucionDpi) {
            charts.evolucionDpi.destroy();
        }
        
        charts.evolucionDpi = new Chart(ctx, {
            type: 'bar',
            data: {
                labels: data.map(item => item.periodo),
                datasets: [
                    { label: 'Con DPI', data: data.map(item => item.conDpi), backgroundColor: COLORS.red, borderColor: COLORS.red, borderWidth: 2 },
                    { label: 'Sin DPI', data: data.map(item => item.sinDpi), backgroundColor: COLORS.success, borderColor: COLORS.success, borderWidth: 2 },
                    { label: 'Sin Información', data: data.map(item => item.dpiNull), backgroundColor: COLORS.lightBlue, borderColor: COLORS.lightBlue, borderWidth: 2 }
                ]
            },
            options: {
                responsive: true,
                maintainAspectRatio: true,
                plugins: { legend: { position: 'top', labels: { font: { size: 11, weight: 'bold' } } } },
                scales: {
                    y: { beginAtZero: true, ticks: { font: { size: 11 } } },
                    x: { ticks: { font: { size: 11 } } }
                }
            }
        });
    } catch (error) {
        console.error('Error al cargar evolución DPI:', error);
    }
}

// ==================== BLOQUE 2: FALTAS POR MES ====================
async function cargarFaltasMes(params) {
    try {
        const response = await fetch(`/dashboard/api/cantidad-faltas-por-mes?${params}`);
        const data = await response.json();
        
        const ctx = document.getElementById('chartFaltasMes').getContext('2d');
        
        if (charts.faltasMes) {
            charts.faltasMes.destroy();
        }
        
        charts.faltasMes = new Chart(ctx, {
            type: 'bar',
            data: {
                labels: data.map(item => item.periodo),
                datasets: [{
                    label: 'Total Faltas',
                    data: data.map(item => item.totalFaltas),
                    backgroundColor: COLORS.red,
                    borderColor: COLORS.red,
                    borderWidth: 2
                }]
            },
            options: {
                responsive: true,
                maintainAspectRatio: true,
                plugins: { legend: { display: false } },
                scales: {
                    y: { beginAtZero: true, ticks: { font: { size: 11 } } },
                    x: { ticks: { font: { size: 11 } } }
                }
            }
        });
    } catch (error) {
        console.error('Error al cargar faltas por mes:', error);
    }
}

// ==================== BLOQUE 2: LLAMADAS POR MES ====================
async function cargarLlamadasMes(params) {
    try {
        const response = await fetch(`/dashboard/api/llamadas-por-mes?${params}`);
        const data = await response.json();
        
        const ctx = document.getElementById('chartLlamadasMes').getContext('2d');
        
        if (charts.llamadasMes) {
            charts.llamadasMes.destroy();
        }
        
        charts.llamadasMes = new Chart(ctx, {
            type: 'bar',
            data: {
                labels: data.map(item => item.periodo),
                datasets: [
                    { label: 'Contestó', data: data.map(item => item.totalContesto), backgroundColor: COLORS.success, borderColor: COLORS.success, borderWidth: 2 },
                    { label: 'No Contestó', data: data.map(item => item.totalNoContesto), backgroundColor: COLORS.red, borderColor: COLORS.red, borderWidth: 2 }
                ]
            },
            options: {
                responsive: true,
                maintainAspectRatio: true,
                plugins: { legend: { position: 'top', labels: { font: { size: 11, weight: 'bold' } } } },
                scales: {
                    y: { beginAtZero: true, ticks: { font: { size: 11 } } },
                    x: { ticks: { font: { size: 11 } } }
                }
            }
        });
    } catch (error) {
        console.error('Error al cargar llamadas por mes:', error);
    }
}

// ==================== SESIONES ====================
async function cargarDatosSesion(nroSesion) {
    const params = obtenerParametrosFiltrosBloque2();
    const paramsWithSesion = `${params}&nroSesion=${nroSesion}`;
    
    try {
        await Promise.all([
            cargarAsistenciaSesion(nroSesion, paramsWithSesion),
            cargarCondicionLlamadaSesion(nroSesion, paramsWithSesion),
            cargarObservacionesSesion(nroSesion, paramsWithSesion)
        ]);
    } catch (error) {
        console.error(`Error al cargar datos de sesión ${nroSesion}:`, error);
    }
}

async function cargarAsistenciaSesion(nroSesion, params) {
    try {
        const response = await fetch(`/dashboard/api/datos-sesion?${params}`);
        const data = await response.json();
        
        if (data.length === 0) return;
        
        const sesionData = data[0];
        const ctx = document.getElementById(`chartAsistenciaS${nroSesion}`).getContext('2d');
        
        const chartKey = `asistenciaS${nroSesion}`;
        if (charts[chartKey]) {
            charts[chartKey].destroy();
        }
        
        charts[chartKey] = new Chart(ctx, {
            type: 'bar',
            data: {
                labels: ['Asistencias', 'Faltas', 'Tardanzas'],
                datasets: [{
                    data: [sesionData.totalAsistencias, sesionData.totalFaltas, sesionData.totalTardanzas],
                    backgroundColor: [COLORS.success, COLORS.red, COLORS.yellow],
                    borderWidth: 2,
                    borderColor: '#fff'
                }]
            },
            options: {
                responsive: true,
                plugins: { legend: { display: false } },
                scales: { y: { beginAtZero: true } }
            }
        });
    } catch (error) {
        console.error(`Error al cargar asistencia sesión ${nroSesion}:`, error);
    }
}

async function cargarCondicionLlamadaSesion(nroSesion, params) {
    try {
        const response = await fetch(`/dashboard/api/condicion-llamada-sesion?${params}`);
        const data = await response.json();
        
        const ctx = document.getElementById(`chartCondicionS${nroSesion}`).getContext('2d');
        
        const chartKey = `condicionS${nroSesion}`;
        if (charts[chartKey]) {
            charts[chartKey].destroy();
        }
        
        charts[chartKey] = new Chart(ctx, {
            type: 'pie',
            data: {
                labels: data.map(item => item.condicionLlamada),
                datasets: [{
                    data: data.map(item => item.total),
                    backgroundColor: [COLORS.success, COLORS.purple, COLORS.orange, COLORS.red, COLORS.lightBlue],
                    borderWidth: 2,
                    borderColor: '#fff'
                }]
            },
            options: {
                responsive: true,
                plugins: {
                    legend: {
                        position: 'bottom',
                        labels: { font: { size: 9 }, padding: 8 }
                    }
                }
            }
        });
    } catch (error) {
        console.error(`Error al cargar condición llamada sesión ${nroSesion}:`, error);
    }
}

async function cargarObservacionesSesion(nroSesion, params) {
    try {
        const response = await fetch(`/dashboard/api/observaciones-sesion?${params}`);
        const data = await response.json();
        
        const container = document.getElementById(`observacionesS${nroSesion}`);
        container.innerHTML = '';
        
        if (data.length === 0) {
            container.innerHTML = '<p class="text-muted">No hay observaciones registradas</p>';
            return;
        }
        
        data.forEach(obs => {
            const div = document.createElement('div');
            div.className = 'observacion-item';
            div.innerHTML = `<strong>${obs.totalOcurrencias}x:</strong> ${obs.observacion}`;
            container.appendChild(div);
        });
    } catch (error) {
        console.error(`Error al cargar observaciones sesión ${nroSesion}:`, error);
    }
}

// ==================== FUNCIONES AUXILIARES ====================
function obtenerColorPorIndice(index) {
    const colores = [COLORS.purple, COLORS.orange, COLORS.lavender, COLORS.lightBlue, COLORS.yellow, COLORS.red];
    return colores[index % colores.length];
}

function getMesNombre(mes) {
    const meses = ['Ene', 'Feb', 'Mar', 'Abr', 'May', 'Jun', 'Jul', 'Ago', 'Sep', 'Oct', 'Nov', 'Dic'];
    return meses[mes - 1];
}

function formatNumber(num) {
    return new Intl.NumberFormat('es-PE').format(num);
}








// ==================== AGREGAR AL dashboard-UNIFICADO.js ====================

// Event Listeners para botones de exportación (agregar en DOMContentLoaded)
document.getElementById('btnExportarGeneral').addEventListener('click', exportarDashboardGeneral);
document.getElementById('btnExportarRendimiento').addEventListener('click', exportarDashboardRendimiento);

// ==================== EXPORTAR DASHBOARD GENERAL ====================
function exportarDashboardGeneral() {
    mostrarLoading(true, 'Generando archivo Excel...');
    
    const params = obtenerParametrosFiltrosBloque1();
    const url = `/dashboard/exportar/general?${params}`;
    
    fetch(url)
        .then(response => {
            if (!response.ok) {
                throw new Error('Error al exportar dashboard');
            }
            return response.blob();
        })
        .then(blob => {
            // Crear link de descarga
            const url = window.URL.createObjectURL(blob);
            const a = document.createElement('a');
            a.style.display = 'none';
            a.href = url;
            a.download = `Dashboard_General_${obtenerFechaActual()}.xlsx`;
            document.body.appendChild(a);
            a.click();
            window.URL.revokeObjectURL(url);
            document.body.removeChild(a);
            
            mostrarExito('Archivo Excel generado correctamente');
        })
        .catch(error => {
            console.error('Error al exportar:', error);
            mostrarError('Error al generar el archivo Excel. Por favor, intente nuevamente.');
        })
        .finally(() => {
            mostrarLoading(false);
        });
}

// ==================== EXPORTAR DASHBOARD RENDIMIENTO ====================
function exportarDashboardRendimiento() {
    mostrarLoading(true, 'Generando archivo Excel...');
    
    const params = obtenerParametrosFiltrosBloque2();
    const url = `/dashboard/exportar/rendimiento?${params}`;
    
    fetch(url)
        .then(response => {
            if (!response.ok) {
                throw new Error('Error al exportar dashboard');
            }
            return response.blob();
        })
        .then(blob => {
            // Crear link de descarga
            const url = window.URL.createObjectURL(blob);
            const a = document.createElement('a');
            a.style.display = 'none';
            a.href = url;
            a.download = `Dashboard_Rendimiento_${obtenerFechaActual()}.xlsx`;
            document.body.appendChild(a);
            a.click();
            window.URL.revokeObjectURL(url);
            document.body.removeChild(a);
            
            mostrarExito('Archivo Excel generado correctamente');
        })
        .catch(error => {
            console.error('Error al exportar:', error);
            mostrarError('Error al generar el archivo Excel. Por favor, intente nuevamente.');
        })
        .finally(() => {
            mostrarLoading(false);
        });
}

// ==================== FUNCIONES AUXILIARES ====================
function obtenerFechaActual() {
    const now = new Date();
    const year = now.getFullYear();
    const month = String(now.getMonth() + 1).padStart(2, '0');
    const day = String(now.getDate()).padStart(2, '0');
    const hours = String(now.getHours()).padStart(2, '0');
    const minutes = String(now.getMinutes()).padStart(2, '0');
    const seconds = String(now.getSeconds()).padStart(2, '0');
    return `${year}${month}${day}_${hours}${minutes}${seconds}`;
}

function mostrarLoading(mostrar, mensaje = 'Cargando...') {
    if (mostrar) {
        // Crear overlay de loading si no existe
        if (!document.getElementById('loadingOverlay')) {
            const overlay = document.createElement('div');
            overlay.id = 'loadingOverlay';
            overlay.style.cssText = `
                position: fixed;
                top: 0;
                left: 0;
                width: 100%;
                height: 100%;
                background: rgba(0, 0, 0, 0.5);
                display: flex;
                justify-content: center;
                align-items: center;
                z-index: 9999;
            `;
            overlay.innerHTML = `
                <div style="background: white; padding: 2rem; border-radius: 10px; text-align: center;">
                    <div class="spinner-border text-primary" role="status">
                        <span class="visually-hidden">Loading...</span>
                    </div>
                    <p class="mt-3 mb-0">${mensaje}</p>
                </div>
            `;
            document.body.appendChild(overlay);
        }
    } else {
        const overlay = document.getElementById('loadingOverlay');
        if (overlay) {
            overlay.remove();
        }
    }
}

function mostrarExito(mensaje) {
    // Usando alert simple (puedes reemplazar con SweetAlert o Toast)
    alert('✓ ' + mensaje);
}

function mostrarError(mensaje) {
    // Usando alert simple (puedes reemplazar con SweetAlert o Toast)
    alert('✗ ' + mensaje);
}