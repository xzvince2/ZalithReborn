package com.kdt;

import android.content.Context;
import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.constraintlayout.widget.ConstraintLayout;

import com.xvince.anim.animations.Animations;
import com.xvince.zenith.databinding.ViewLoggerBinding;
import com.xvince.zenith.setting.AllSettings;
import com.xvince.zenith.utils.anim.ViewAnimUtils;

import net.kdt.pojavlaunch.Logger;

import java.util.ArrayDeque;

/**
 * A class able to display logs to the user.
 * It has support for the Logger class
 */
public class LoggerView extends ConstraintLayout {
    private Logger.eventLogListener mLogListener;
    private static final int MAX_LINES = 1000, TRIM_LINES = 200;
    private int mLineCount = 0;
    private static final long FLUSH_DELAY_MS = 100;
    private final ArrayDeque<String> mPending = new ArrayDeque<>();
    private boolean mFlushScheduled = false;
    private ViewLoggerBinding binding;
    private boolean isShowing = false;

    public LoggerView(@NonNull Context context) {
        this(context, null);
    }

    public LoggerView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    @Override
    public void setVisibility(int visibility) {
        super.setVisibility(visibility);
        // Triggers the log view shown state by default when viewing it
        binding.toggleLog.setChecked(visibility == VISIBLE);
    }

    public void toggleViewWithAnim() {
        setVisibilityWithAnim(!isShowing);
    }

    public void setVisibilityWithAnim(boolean visibility) {
        if (isShowing == visibility) return;
        isShowing = visibility;

        ViewAnimUtils.setViewAnim(this,
                visibility ? Animations.BounceInUp : Animations.SlideOutDown,
                (long) (AllSettings.getAnimationSpeed().getValue() * 0.7),
                () -> setVisibility(VISIBLE),
                () -> setVisibility(visibility ? VISIBLE : GONE));
    }

    /**
     * 强制展示日志，如果点击关闭按钮，那么将进行回调
     */
    public void forceShow(OnCloseClickListener listener) {
        setVisibilityWithAnim(true);
        binding.cancel.setOnClickListener(v -> listener.onClick());
    }

    /**
     * Inflate the layout, and add component behaviors
     */
    private void init() {
        binding = ViewLoggerBinding.inflate(LayoutInflater.from(getContext()), this, true);

        binding.logView.setTypeface(Typeface.MONOSPACE);
        //TODO clamp the max text so it doesn't go oob
        binding.logView.setMaxLines(Integer.MAX_VALUE);
        binding.logView.setEllipsize(null);
        binding.logView.setVisibility(GONE);

        // Toggle log visibility
        binding.toggleLog.setOnCheckedChangeListener(
                (compoundButton, isChecked) -> {
                    binding.logView.setVisibility(isChecked ? VISIBLE : GONE);
                    if (isChecked) {
                        Logger.setLogListener(mLogListener);
                    } else {
                        binding.logView.setText("");
                        mLineCount = 0;
                        Logger.setLogListener(null); // Makes the JNI code be able to skip expensive logger callbacks
                        // NOTE: was tested by rapidly smashing the log on/off button, no sync issues found :)
                    }
                });
        binding.toggleLog.setChecked(false);

        // Remove the loggerView from the user View
        binding.cancel.setOnClickListener(view -> setVisibilityWithAnim(false));

        // Set the scroll view
        binding.scroll.setKeepFocusing(true);

        //Set up the autoscroll switch
        binding.toggleAutoscroll.setOnCheckedChangeListener(
                (compoundButton, isChecked) -> {
                    if (isChecked) binding.scroll.fullScroll(View.FOCUS_DOWN);
                    binding.scroll.setKeepFocusing(isChecked);
                }
        );
        binding.toggleAutoscroll.setChecked(true);

        // Listen to logs
        mLogListener = text -> {
            if (binding.logView.getVisibility() != VISIBLE) return;
            // Lines are drawn in batches, one UI task per line would freeze the app on heavy output
            synchronized (mPending) {
                mPending.add(text);
                if (mPending.size() > MAX_LINES) mPending.poll();
                if (mFlushScheduled) return;
                mFlushScheduled = true;
            }
            postDelayed(this::flushLines, FLUSH_DELAY_MS);
        };
    }

    private void flushLines() {
        String[] lines;
        synchronized (mPending) {
            lines = mPending.toArray(new String[0]);
            mPending.clear();
            mFlushScheduled = false;
        }
        if (binding.logView.getVisibility() != VISIBLE) return;
        for (String line : lines) appendLine(line);
        if (binding.scroll.isKeepFocusing())
            binding.scroll.fullScroll(View.FOCUS_DOWN);
    }

    /** Errors are shown in red and warnings in amber */
    private void appendLine(String text) {
        int color = 0;
        if (text.contains("ERROR") || text.contains("FATAL") || text.contains("Exception")) color = 0xFFFF8A80;
        else if (text.contains("WARN")) color = 0xFFFFD180;

        SpannableString line = new SpannableString(text + '\n');
        if (color != 0) line.setSpan(new ForegroundColorSpan(color), 0, line.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        binding.logView.append(line);
        trimLines();
    }

    /** Keeps only the newest lines, the log file still has everything */
    private void trimLines() {
        if (++mLineCount <= MAX_LINES + TRIM_LINES) return;
        CharSequence text = binding.logView.getText();
        int end = 0, removed = 0;
        for (; end < text.length() && mLineCount - removed > MAX_LINES; end++) {
            if (text.charAt(end) == '\n') removed++;
        }
        binding.logView.getEditableText().delete(0, end);
        mLineCount -= removed;
    }

    public ViewLoggerBinding getBinding() {
        return binding;
    }

    public interface OnCloseClickListener {
        void onClick();
    }
}
