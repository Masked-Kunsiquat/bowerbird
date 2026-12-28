package com.lattice.features.settings.licenses

import com.lattice.core.data.testing.await
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.flow.first

class LicensesViewModelTest {
    @Test fun theListIsReadFromTheSource() {
        val vm = LicensesViewModel { LICENSES_JSON }
        val loaded = await { vm.state.first { it !is LicensesUiState.Loading } }
        assertIs<LicensesUiState.Loaded>(loaded)
        assertEquals(3, loaded.libraries.size)
    }

    @Test fun anUnreadableListSaysSo() {
        val vm = LicensesViewModel { error("no resource") }
        assertIs<LicensesUiState.Failed>(await { vm.state.first { it !is LicensesUiState.Loading } })
    }
}
