package com.enzodscp.valowidget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

// Barre centrée sur zéro : la perte moyenne part vers la gauche, le gain moyen vers la droite
public class BarreMmr extends View {

    private static final float RR_MAX = 35f; // valeur qui remplit toute une moitié

    private final Paint fond = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barre = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint repere = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float gain, perte;

    // Constructeur utilisé par Android quand la vue est écrite dans un layout XML
    public BarreMmr(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        fond.setColor(ContextCompat.getColor(context, R.color.valo_fond));
        repere.setColor(ContextCompat.getColor(context, R.color.valo_texte));
    }

    public void setValeurs(float gain, float perte, int couleur) {
        this.gain = gain;
        this.perte = perte;
        barre.setColor(couleur);
        invalidate(); // demande à Android de rappeler onDraw
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        float largeur = getWidth(), hauteur = getHeight(), centre = largeur / 2f;
        float gauche = centre - Math.min(perte, RR_MAX) / RR_MAX * centre;
        float droite = centre + Math.min(gain, RR_MAX) / RR_MAX * centre;
        float trait = getResources().getDisplayMetrics().density; // 1 dp

        canvas.drawRect(0, 0, largeur, hauteur, fond);
        canvas.drawRect(gauche, 0, droite, hauteur, barre);
        canvas.drawRect(centre - trait, 0, centre + trait, hauteur, repere); // le zéro
    }
}
