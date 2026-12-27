package com.hpp.accountantpro.ui.sales;

import android.content.Context;
import android.util.AttributeSet;
import android.util.TypedValue;
import androidx.appcompat.widget.AppCompatEditText;

/** Keep the entire amount readable, allowing horizontal editing for very long values. */
public final class PaidAmountField extends AppCompatEditText {
    private final float preferred;

    public PaidAmountField(Context context, AttributeSet attrs) {
        super(context, attrs);
        preferred = getTextSize();
    }

    @Override protected void onTextChanged(CharSequence text, int start, int before, int count) {
        super.onTextChanged(text, start, before, count);
        requestLayout();
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int available = MeasureSpec.getSize(widthSpec) - getCompoundPaddingLeft() - getCompoundPaddingRight() - 4;
        if (available > 0 && preferred > 0) {
            CharSequence value = length() == 0 ? getHint() : getText();
            float width = value == null ? 0 : getPaint().measureText(value, 0, value.length());
            float min = 12 * getResources().getDisplayMetrics().density;
            float size = width > 0 ? Math.min(preferred, Math.max(min, getTextSize() * available / width)) : preferred;
            if (Math.abs(size - getTextSize()) > 0.25f) setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
        }
        super.onMeasure(widthSpec, heightSpec);
    }
}
