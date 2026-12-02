package com.meamank.pixelsms.ui.finance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.meamank.pixelsms.data.finance.FinanceContainer
import kotlinx.coroutines.Dispatchers

/** Builds the finance dashboard ViewModel against the manual [FinanceContainer] graph. */
class FinanceViewModelFactory(
    private val container: FinanceContainer,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(FinanceViewModel::class.java)) {
            "Unsupported ViewModel: ${modelClass.name}"
        }
        return FinanceViewModel(
            financeRepository = container.repository,
            settingsRepository = container.settings,
            messageLookup = container.messageLookup,
            balanceVisibility = container.balanceVisibility,
            ioDispatcher = Dispatchers.IO,
        ) as T
    }
}

/** Builds the account-detail ViewModel for one (last-4, bank) account. */
class AccountDetailViewModelFactory(
    private val container: FinanceContainer,
    private val accountNumber: String,
    private val bankName: String,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(AccountDetailViewModel::class.java)) {
            "Unsupported ViewModel: ${modelClass.name}"
        }
        return AccountDetailViewModel(
            accountNumber = accountNumber,
            bankName = bankName,
            financeRepository = container.repository,
            settingsRepository = container.settings,
            messageLookup = container.messageLookup,
            balanceVisibility = container.balanceVisibility,
            ioDispatcher = Dispatchers.IO,
        ) as T
    }
}
