package studio.topt.webserver.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.widget.Button;

/**
 * A Button that draws its icon and label as one centered horizontal group.
 * The button's text remains unchanged for accessibility and existing Java logic.
 */
public class IconTextButton extends Button {
    private Drawable icon;
    private int iconSizePx;
    private int iconGapPx;

    public IconTextButton(Context context) {
        super(context);
    }

    public IconTextButton(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public IconTextButton(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    public void setIconResource(int resourceId, int sizeDp, int gapDp) {
        icon = resourceId == 0 ? null : getContext().getDrawable(resourceId);
        if (icon != null) icon = icon.mutate();
        iconSizePx = dp(sizeDp);
        iconGapPx = dp(gapDp);
        invalidate();
    }

    public void setIconTint(int color) {
        if (icon != null) {
            icon.setTint(color);
            invalidate();
        }
    }

    private int dp(float value) {
        return (int) (TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()) + 0.5f);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        CharSequence label = getText();
        if (icon == null || label == null || label.length() == 0) {
            super.onDraw(canvas);
            return;
        }

        float labelWidth = getPaint().measureText(label.toString());
        float iconAndGap = iconSizePx + iconGapPx;
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;

        // Shift the centered label by half the icon group so icon + label as a
        // whole remains centered, rather than pinning the icon to the button edge.
        float labelShift = iconAndGap / 2f * (rtl ? -1f : 1f);
        canvas.save();
        canvas.translate(labelShift, 0f);
        super.onDraw(canvas);
        canvas.restore();

        float groupWidth = iconAndGap + labelWidth;
        float groupLeft = (getWidth() - groupWidth) / 2f;
        float iconLeft = rtl ? groupLeft + labelWidth + iconGapPx : groupLeft;
        float iconTop = (getHeight() - iconSizePx) / 2f;

        icon.setAlpha(isEnabled() ? 255 : 112);
        icon.setBounds(
                Math.round(iconLeft),
                Math.round(iconTop),
                Math.round(iconLeft + iconSizePx),
                Math.round(iconTop + iconSizePx));
        icon.draw(canvas);
        icon.setAlpha(255);
    }
}
