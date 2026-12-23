package com.hpp.accountantpro.ui.auth;

import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.ui.base.ExpressiveBottomSheetDialogFragment;

/**
 * شيت طلب تفعيل الموقع لاكتشاف عملة الدولة تلقائياً (أو اختيار العملة المحلية الافتراضية).
 */
public class LocationCurrencyBottomSheet extends ExpressiveBottomSheetDialogFragment {

    public interface OnCurrencyChoiceListener {
        void onEnableLocation();
        void onUseLocalCurrency();
    }

    private OnCurrencyChoiceListener listener;

    public static LocationCurrencyBottomSheet newInstance() {
        return new LocationCurrencyBottomSheet();
    }

    public void setOnCurrencyChoiceListener(@Nullable OnCurrencyChoiceListener listener) {
        this.listener = listener;
    }

    @Override
    protected int getContentLayoutRes() {
        return R.layout.sheet_location_currency;
    }

    @Override
    protected boolean isSheetCancelable() {
        return false;
    }

    @Override
    protected boolean isSheetDraggable() {
        return false;
    }

    @Override
    protected void onSheetViewCreated(@NonNull View contentView, @Nullable Bundle savedInstanceState) {
        contentView.findViewById(R.id.btnEnableLocation).setOnClickListener(v -> {
            if (!isAdded()) return;
            dismissAllowingStateLoss();
            if (listener != null) listener.onEnableLocation();
        });
        contentView.findViewById(R.id.btnUseLocalCurrency).setOnClickListener(v -> {
            if (!isAdded()) return;
            dismissAllowingStateLoss();
            if (listener != null) listener.onUseLocalCurrency();
        });
    }
}
