package gc.cp.jsj.feature.recipe.common.widget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Path;
import android.util.AttributeSet;
import android.widget.ImageView;

/** Clip the bitmap itself, consistently in hardware rendering and host-side previews. */
@android.annotation.SuppressLint("AppCompatCustomView") // Recipe UI uses the framework theme, not AppCompat.
public final class RoundedImageView extends ImageView {
    private final Path clip = new Path();
    private float radius;
    public RoundedImageView(Context context) { this(context, null); }
    public RoundedImageView(Context context, AttributeSet attributes) {
        super(context, attributes); radius = 14 * getResources().getDisplayMetrics().density;
    }
    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight); updateClip();
    }
    public void setCornerRadiusDp(float radiusDp) {
        radius = Math.max(0, radiusDp) * getResources().getDisplayMetrics().density;
        updateClip(); invalidate();
    }
    private void updateClip() {
        clip.reset(); clip.addRoundRect(0, 0, getWidth(), getHeight(), radius, radius, Path.Direction.CW);
    }
    @Override protected void onDraw(Canvas canvas) {
        int saved = canvas.save(); canvas.clipPath(clip); super.onDraw(canvas); canvas.restoreToCount(saved);
    }
}
