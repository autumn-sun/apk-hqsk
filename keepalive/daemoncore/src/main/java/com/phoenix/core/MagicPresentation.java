package com.phoenix.core;

import android.app.Presentation;
import android.content.Context;
import android.view.Display;
import android.view.Window;

public class MagicPresentation extends Presentation {

    public MagicPresentation(Context context0, Display display0) {
        super(context0, display0);
        Window window0 = this.getWindow();
        window0.setFlags(8, 8);
    }
}
