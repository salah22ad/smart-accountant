package com.hpp.accountantpro.utils;

import android.content.*;
import android.net.Uri;
import android.view.View;
import android.widget.*;
import com.hpp.accountantpro.R;

public final class ImportTemplates {
    private ImportTemplates(){}
    public static String file(Context context,boolean partners){
        boolean arabic="ar".equals(context.getResources().getConfiguration().getLocales().get(0).getLanguage());
        return (partners?"partners":"products")+(arabic?"-ar":"-en")+".xlsx";
    }
    public static void link(View view, boolean partners){
        view.setOnClickListener(v->{
            Context context=v.getContext();
            Uri uri=Uri.parse("https://safi-hpp.web.app/templates/"+file(context,partners));
            try { context.startActivity(new Intent(Intent.ACTION_VIEW,uri)); }
            catch(ActivityNotFoundException e){Toast.makeText(context,uri.toString(),Toast.LENGTH_LONG).show();}
        });
    }
}
