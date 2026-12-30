package com.hpp.accountantpro.ui.partners;

import android.view.View;
import android.widget.EditText;
import android.widget.RadioGroup;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.utils.PartnerOpening;

public final class OpeningField {
    private final View panel;
    private final EditText amount;
    private final RadioGroup side;

    public OpeningField(View root,boolean visible,boolean supplier){
        panel=root.findViewById(R.id.openingPanel);
        panel.setVisibility(visible?View.VISIBLE:View.GONE);
        amount=root.findViewById(R.id.etOpeningBalance);
        side=root.findViewById(R.id.openingSide);
        reset(supplier);
    }

    public void reset(boolean supplier){
        amount.setText("");
        defaultSide(supplier);
    }

    public void defaultSide(boolean supplier){
        if(amount.length()==0) side.check(supplier?R.id.openingCredit:R.id.openingDebit);
    }

    public Double read(){
        if(panel.getVisibility()!=View.VISIBLE) return 0d;
        try {
            return PartnerOpening.read(amount.getText().toString(),side.getCheckedRadioButtonId()==R.id.openingCredit);
        } catch(IllegalArgumentException invalid){
            amount.setError(amount.getContext().getString(R.string.invalid126));
            amount.requestFocus();
            return null;
        }
    }
}
