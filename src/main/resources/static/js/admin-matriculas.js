/**
 * admin-matriculas.js
 * Coordinador principal del módulo Matrículas.
 * Gestiona tabs, delega a submódulos y orquesta refrescos.
 * Expone: window.AdminMatriculas = { init, refresh }
 */
window.AdminMatriculas = (() => {
    'use strict';

    const $ = (id) => document.getElementById(id);

    const state = {
        mounted:      false,
        activeTab:    'LISTADO',
        listadoDirty: false,
    };

    // =========================================================================
    // INIT / REFRESH  (punto de entrada llamado por admin.js)
    // =========================================================================

    function init() {
        if (state.mounted) return;
        state.mounted = true;

        wireTabsNav();
        wireDataChangedEvent();

        // Inicializar el tab activo por defecto (LISTADO)
        window.AdminMatriculasListado?.init();
    }

    function refresh() {
        if (state.activeTab === 'LISTADO') {
            window.AdminMatriculasListado?.refresh();
        }
        // El tab manual no necesita refresco automático
    }

    // =========================================================================
    // NAVEGACIÓN DE TABS
    // =========================================================================

    function wireTabsNav() {
        document.querySelectorAll('[data-mat-tab]').forEach(btn => {
            btn.addEventListener('click', () => activarTab(btn.dataset.matTab));
        });
    }

    function activarTab(tab) {
        state.activeTab = tab;
        const isListado = tab === 'LISTADO';

        // Paneles
        $('matPanelListado')?.classList.toggle('d-none', !isListado);
        $('matPanelManual')?.classList.toggle('d-none',   isListado);

        // Botones de tab
        document.querySelectorAll('[data-mat-tab]').forEach(btn => {
            btn.classList.toggle('active', btn.dataset.matTab === tab);
        });

        if (isListado) {
            // Al volver al listado: refrescar si el manual creó algo
            if (state.listadoDirty) {
                state.listadoDirty = false;
                window.AdminMatriculasListado?.refresh();
            }
        } else {
            // Al entrar al tab manual: inicializar si es la primera vez
            window.AdminMatriculasManual?.init();
        }
    }

    // =========================================================================
    // REACTIVIDAD: escucha creaciones manuales
    // =========================================================================

    function wireDataChangedEvent() {
        window.addEventListener('admin:data-changed', (e) => {
            if (e.detail?.source !== 'matriculas') return;
            if (e.detail?.action === 'manual-created') {
                if (state.activeTab === 'LISTADO') {
                    window.AdminMatriculasListado?.refresh();
                } else {
                    // Marcamos para refrescar cuando el usuario vuelva al tab listado
                    state.listadoDirty = true;
                }
            }
        });
    }

    return { init, refresh };
})();
