package net.kdt.pojavlaunch;

import net.kdt.pojavlaunch.customcontrols.gamepad.Gamepad;
import com.xvince.zenith.ui.dialog.EditTextDialog;
import com.xvince.zenith.ui.dialog.SelectOptionDialog;
import android.widget.EditText;
import com.xvince.zenith.feature.record.AudioTap;
import com.xvince.zenith.feature.record.ScreenRecorder;
import static net.kdt.pojavlaunch.Tools.currentDisplayMetrics;
import static org.lwjgl.glfw.CallbackBridge.sendKeyPress;
import static org.lwjgl.glfw.CallbackBridge.windowHeight;
import static org.lwjgl.glfw.CallbackBridge.windowWidth;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.os.IBinder;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowManager;
import android.widget.CompoundButton;
import android.widget.SeekBar;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.drawerlayout.widget.DrawerLayout;

import com.xvince.anim.AnimPlayer;
import com.xvince.anim.animations.Animations;
import com.xvince.zenith.R;
import com.xvince.zenith.context.ContextExecutor;
import com.xvince.zenith.databinding.ActivityGameBinding;
import com.xvince.zenith.databinding.ViewControlMenuBinding;
import com.xvince.zenith.databinding.ViewGameMenuBinding;
import com.xvince.zenith.event.single.RefreshHotbarEvent;
import com.xvince.zenith.event.value.HotbarChangeEvent;
import com.xvince.zenith.feature.MCOptions;
import com.xvince.zenith.feature.ProfileLanguageSelector;
import com.xvince.zenith.feature.background.BackgroundManager;
import com.xvince.zenith.feature.background.BackgroundType;
import com.xvince.zenith.feature.log.Logging;
import com.xvince.zenith.feature.version.Version;
import com.xvince.zenith.feature.version.VersionInfo;
import com.xvince.zenith.launch.LaunchGame;
import com.xvince.zenith.listener.SimpleTextWatcher;
import com.xvince.zenith.plugins.driver.DriverPluginManager;
import com.xvince.zenith.renderer.Renderers;
import com.xvince.zenith.setting.AllSettings;
import com.xvince.zenith.setting.AllStaticSettings;
import com.xvince.zenith.task.Task;
import com.xvince.zenith.task.TaskExecutors;
import com.xvince.zenith.ui.activity.BaseActivity;
import com.xvince.zenith.ui.dialog.KeyboardDialog;
import com.xvince.zenith.ui.dialog.SelectControlsDialog;
import com.xvince.zenith.ui.dialog.SelectMouseDialog;
import com.xvince.zenith.ui.fragment.settings.VideoSettingsFragment;
import com.xvince.zenith.ui.subassembly.adapter.ObjectSpinnerAdapter;
import com.xvince.zenith.ui.subassembly.hotbar.HotbarType;
import com.xvince.zenith.ui.subassembly.hotbar.HotbarUtils;
import com.xvince.zenith.ui.subassembly.menu.ControlMenu;
import com.xvince.zenith.ui.subassembly.menu.MenuUtils;
import com.xvince.zenith.ui.subassembly.view.GameMenuViewWrapper;
import com.xvince.zenith.ui.subassembly.view.PerfHud;
import com.xvince.zenith.utils.path.PathManager;
import com.xvince.zenith.utils.ZHTools;
import com.xvince.zenith.utils.anim.AnimUtils;
import com.xvince.zenith.utils.file.FileTools;
import com.xvince.zenith.utils.stringutils.StringUtils;
import com.skydoves.powerspinner.OnSpinnerItemSelectedListener;

import net.kdt.pojavlaunch.customcontrols.ControlButtonMenuListener;
import net.kdt.pojavlaunch.customcontrols.ControlLayout;
import net.kdt.pojavlaunch.customcontrols.CustomControls;
import net.kdt.pojavlaunch.customcontrols.EditorExitable;
import net.kdt.pojavlaunch.customcontrols.keyboard.LwjglCharSender;
import net.kdt.pojavlaunch.customcontrols.keyboard.TouchCharInput;
import net.kdt.pojavlaunch.customcontrols.mouse.GyroControl;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.services.GameService;

import org.greenrobot.eventbus.EventBus;
import org.lwjgl.glfw.CallbackBridge;

import java.io.File;
import java.io.IOException;

public class MainActivity extends BaseActivity implements ControlButtonMenuListener, EditorExitable, ServiceConnection, ViewTreeObserver.OnGlobalLayoutListener {
    public static volatile ClipboardManager GLOBAL_CLIPBOARD;
    private com.xvince.zenith.terracotta.TerracottaDialog terracottaDialog;
    public static final String INTENT_VERSION = "intent_version";

    volatile public static boolean isInputStackCall;

    @SuppressLint("StaticFieldLeak")
    private static ActivityGameBinding binding = null;
    public static TouchCharInput touchCharInput;
    private GameMenuViewWrapper mGameMenuWrapper;
    private PerfHud mPerfHud;
    private GyroControl mGyroControl;
    private KeyboardDialog keyboardDialog;

    private Version minecraftVersion;

    private ViewGameMenuBinding mGameMenuBinding;
    private ViewControlMenuBinding mControlSettingsBinding;
    private MenuSettingsInitListener mMenuSettingsInitListener;
    boolean isInEditor;

    private SimpleTextWatcher mInputWatcher;
    private final AnimPlayer mInputPreviewAnim = new AnimPlayer();
    boolean isKeyboardVisible = false;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        //Has to happen before the game opens its audio device
        AudioTap.install();
        minecraftVersion = getIntent().getParcelableExtra(INTENT_VERSION);
        if (minecraftVersion == null) throw new RuntimeException("The game version is not selected!");

        MCOptions.INSTANCE.setup(this, () -> minecraftVersion);
        com.xvince.zenith.feature.discord.DiscordPresence.start(this, minecraftVersion.getVersionName());
        if (AllSettings.getAutoSetGameLanguage().getValue()) {
            ProfileLanguageSelector.setGameLanguage(minecraftVersion, AllSettings.getGameLanguageOverridden().getValue());
        }
        com.xvince.zenith.feature.PerformancePreset.apply();

        Intent gameServiceIntent = new Intent(this, GameService.class);
        // Start the service a bit early
        ContextCompat.startForegroundService(this, gameServiceIntent);
        initLayout();
        CallbackBridge.addGrabListener(binding.mainTouchpad);
        CallbackBridge.addGrabListener(binding.mainGameRenderView);
        mGyroControl = new GyroControl(this);

        Window window = getWindow();
        // Enabling this on TextureView results in a broken white result
        if(AllSettings.getAlternateSurface().getValue()) window.setBackgroundDrawable(null);
        else window.setBackgroundDrawable(new ColorDrawable(Color.BLACK));

        // Set the sustained performance mode for available APIs
        window.setSustainedPerformanceMode(AllSettings.getSustainedPerformance().getValue());

        // 防止系统息屏
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        ControlLayout controlLayout = binding.mainControlLayout;
        mControlSettingsBinding = ViewControlMenuBinding.inflate(getLayoutInflater());
        new ControlMenu(this, this, mControlSettingsBinding, controlLayout, false);
        mControlSettingsBinding.saveAndExport.setVisibility(View.GONE);

        binding.mainControlLayout.setModifiable(false);

        //Now, attach to the service. The game will only start when this happens, to make sure that we know the right state.
        bindService(gameServiceIntent, this, 0);

        //初始化输入监听器，当输入法遮挡了游戏画面时，将设置这个监听器
        mInputWatcher = s -> binding.inputPreview.setText(s.toString().trim());
        getWindow().getDecorView().getViewTreeObserver().addOnGlobalLayoutListener(this);
    }

    private com.xvince.zenith.feature.controls.Zl2Overlay mZl2Controls;

    protected void initLayout() {
        binding = ActivityGameBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        mGameMenuWrapper = new GameMenuViewWrapper(this, v -> onClickedMenu(), true, keys -> {
            pressKeys(keys);
            return kotlin.Unit.INSTANCE;
        });
        mPerfHud = new PerfHud(this);
        touchCharInput = binding.mainTouchCharInput;

        BackgroundManager.setBackgroundImage(this, BackgroundType.IN_GAME, binding.backgroundView, null);

        keyboardDialog = new KeyboardDialog(this).setShowSpecialButtons(false);

        binding.mainControlLayout.setMenuListener(this);
        mZl2Controls = new com.xvince.zenith.feature.controls.Zl2Overlay(
                binding.mainZl2Controls, binding.mainControlLayout,
                this::onClickedMenu, MainActivity::switchKeyboardState);

        binding.mainDrawerOptions.setScrimColor(Color.TRANSPARENT);
        binding.mainDrawerOptions.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED);

        try {
            File latestLogFile = new File(PathManager.DIR_GAME_HOME, "latestlog.txt");
            if(!latestLogFile.exists() && !latestLogFile.createNewFile())
                throw new IOException("Failed to create a new log file");
            Logger.begin(latestLogFile.getAbsolutePath());
            // FIXME: is it safe for multi thread?
            GLOBAL_CLIPBOARD = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            binding.mainTouchCharInput.setCharacterSender(new LwjglCharSender());

            Logging.i("RdrDebug","__P_renderer=" + minecraftVersion.getRenderer());
            Renderers.INSTANCE.setCurrentRenderer(this, minecraftVersion.getRenderer(), false);
            DriverPluginManager.setDriverByName(minecraftVersion.getDriver());

            setTitle("Minecraft " + minecraftVersion.getVersionName());

            // Minecraft 1.13+
            JMinecraftVersionList.Version mVersionInfo = Tools.getVersionInfo(minecraftVersion);
            isInputStackCall = mVersionInfo.arguments != null;
            CallbackBridge.nativeSetUseInputStackQueue(isInputStackCall);

            Tools.getDisplayMetrics(this);
            windowWidth = Tools.getDisplayFriendlyRes(currentDisplayMetrics.widthPixels, 1f);
            windowHeight = Tools.getDisplayFriendlyRes(currentDisplayMetrics.heightPixels, 1f);

            // Menu
            mGameMenuBinding = ViewGameMenuBinding.inflate(getLayoutInflater());
            mMenuSettingsInitListener = new MenuSettingsInitListener(mGameMenuBinding);

            binding.mainNavigationView.removeAllViews();
            binding.mainNavigationView.addView(mGameMenuBinding.getRoot());

            binding.mainDrawerOptions.addDrawerListener(mMenuSettingsInitListener);
            binding.mainDrawerOptions.closeDrawers();

            binding.mainGameRenderView.setSurfaceReadyListener(() -> {
                try {
                    // Setup virtual mouse right before launching
                    if (AllSettings.getVirtualMouseStart().getValue()) {
                        binding.mainTouchpad.post(() -> binding.mainTouchpad.switchState());
                    }
                    LaunchGame.runGame(this, minecraftVersion, mVersionInfo);
                } catch (Throwable e) {
                    Tools.showErrorRemote(e);
                }
            });

            binding.mainGameRenderView.setOnRenderingStartedListener(() -> {
                //彻底清除背景图片，确保一些设备不再出现“半透明渲染”的问题
                BackgroundManager.clearBackgroundImage(binding.backgroundView);
                Logging.i("Rendering Game", "The game rendering has started, " +
                        "and the background image has been cleared to prevent certain issues from occurring.");
            });

            if (AllSettings.getEnableLogOutput().getValue()) binding.mainLoggerView.setVisibilityWithAnim(true);

            String mcInfo = "";
            VersionInfo versionInfo = minecraftVersion.getVersionInfo();
            if (versionInfo != null) {
                mcInfo = versionInfo.getInfoString();
            }
            String tipString = StringUtils.insertNewline(
                    binding.gameTipText.getText(),
                    StringUtils.insertSpace(getString(R.string.game_tip_version), minecraftVersion.getVersionName())
            );
            if (!mcInfo.isEmpty()) {
                tipString = StringUtils.insertNewline(tipString, StringUtils.insertSpace(getString(R.string.game_tip_mc_info), mcInfo));
            }
            binding.gameTipText.setText(tipString);
            // The log is already open: keep the popup out of its way
            if (AllSettings.getEnableLogOutput().getValue()) binding.gameTip.setTranslationX(100000);
            binding.gameTipClose.setOnClickListener(v -> {
                binding.gameTip.animate().cancel();
                binding.gameTip.clearAnimation();
                ((android.view.ViewGroup) binding.gameTip.getParent()).removeView(binding.gameTip);
            });
            AnimUtils.setVisibilityAnim(binding.gameTip, 1000, true, 300, new AnimUtils.AnimationListener() {
                @Override public void onStart() {}
                @Override public void onEnd() {
                    AnimUtils.setVisibilityAnim(binding.gameTip, 15000, false, 300, null);
                }
            });
        } catch (Throwable e) {
            Tools.showError(this, e, true);
        }
    }

    private static final int[] FRAME_GEN_HEIGHTS = {540, 720, 1080};

    /** Type, multiplier and, for LSFG, optical flow and generation resolution */
    private void bindFrameGeneration() {
        if (!AllSettings.getFrameGeneration().getValue()) return;
        boolean lsfg = new File(PathManager.DIR_FILE, "framegen/Lossless.dll").exists()
                && new File(PathManager.DIR_NATIVE_LIB, "libbloodframe.so").exists();
        boolean winfg = new File(PathManager.DIR_NATIVE_LIB, "libwinfg.so").exists();
        if (!lsfg && !winfg) return;

        ViewGameMenuBinding menu = mGameMenuBinding;
        for (View card : new View[]{menu.frameGenHeader, menu.frameGenTypeCard, menu.frameGenMultiplierCard,
                menu.frameGenUnlimitedCard}) card.setVisibility(View.VISIBLE);
        boolean useLsfg = lsfg && (!winfg || "lsfg".equals(AllSettings.getFrameGenEngine().getValue()));
        ObjectSpinnerAdapter<Integer> engines = new ObjectSpinnerAdapter<>(menu.frameGenEngine, engine -> {
            if (engine == 0) return getString(lsfg ? R.string.frame_gen_engine_lsfg : R.string.frame_gen_engine_lsfg_missing);
            return getString(winfg ? R.string.frame_gen_engine_winfg : R.string.frame_gen_engine_winfg_missing);
        });
        engines.setItems(java.util.Arrays.asList(0, 1));
        menu.frameGenEngine.setSpinnerAdapter(engines);
        menu.frameGenEngine.selectItemByIndex(useLsfg ? 0 : 1);
        //An engine that can't run here snaps back to the other one
        menu.frameGenEngine.setOnSpinnerItemSelectedListener((oldIndex, oldItem, newIndex, newItem) -> {
            if (newIndex == 0 ? !lsfg : !winfg) menu.frameGenEngine.selectItemByIndex(1 - newIndex);
            else applyFrameGeneration(true);
        });
        int[] multipliers = {R.id.frame_gen_x1, R.id.frame_gen_x2, R.id.frame_gen_x3, R.id.frame_gen_x4};
        int multiplier = Math.max(1, Math.min(4, AllSettings.getFrameGenMultiplier().getValue()));
        menu.frameGenMultiplier.check(multipliers[multiplier - 1]);
        int[] resolutions = {R.id.frame_gen_540, R.id.frame_gen_720, R.id.frame_gen_1080};
        menu.frameGenResolution.check(resolutions[Math.max(0, Math.min(2, AllSettings.getFrameGenResolution().getValue()))]);
        menu.frameGenFlow.setProgress((AllSettings.getFrameGenFlow().getValue() - 25) / 5);
        int savedCap = AllSettings.getFrameGenFpsCap().getValue();
        menu.frameGenCap.setProgress(savedCap <= 0 ? 19 : (Math.max(30, Math.min(120, savedCap)) - 30) / 5);
        applyFrameGeneration(false);

        menu.frameGenCap.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(android.widget.SeekBar bar, int progress, boolean fromUser) {
                showFrameGenCap(progress);
            }
            @Override
            public void onStartTrackingTouch(android.widget.SeekBar bar) {}
            @Override
            public void onStopTrackingTouch(android.widget.SeekBar bar) {
                applyFrameGeneration(true);
            }
        });
        menu.frameGenMultiplier.setOnCheckedChangeListener((group, id) -> applyFrameGeneration(true));
        menu.frameGenResolution.setOnCheckedChangeListener((group, id) -> applyFrameGeneration(true));
        menu.frameGenFlow.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(android.widget.SeekBar bar, int progress, boolean fromUser) {
                menu.frameGenFlowLabel.setText(getString(R.string.frame_gen_menu_flow, 25 + progress * 5));
            }
            @Override
            public void onStartTrackingTouch(android.widget.SeekBar bar) {}
            //Changing restarts the generator, so only do it once the finger is lifted
            @Override
            public void onStopTrackingTouch(android.widget.SeekBar bar) {
                applyFrameGeneration(true);
            }
        });
    }

    private void applyFrameGeneration(boolean save) {
        ViewGameMenuBinding menu = mGameMenuBinding;
        boolean lsfg = menu.frameGenEngine.getSelectedIndex() == 0;
        int step = Math.max(0, menu.frameGenMultiplier.indexOfChild(
                menu.frameGenMultiplier.findViewById(menu.frameGenMultiplier.getCheckedRadioButtonId())));
        int resolution = Math.max(0, menu.frameGenResolution.indexOfChild(
                menu.frameGenResolution.findViewById(menu.frameGenResolution.getCheckedRadioButtonId())));
        int flow = 25 + menu.frameGenFlow.getProgress() * 5;
        menu.frameGenFlowLabel.setText(getString(R.string.frame_gen_menu_flow, flow));
        menu.frameGenLsfgOptions.setVisibility(lsfg ? View.VISIBLE : View.GONE);
        int progress = menu.frameGenCap.getProgress();
        int cap = progress >= 19 ? 0 : 30 + progress * 5;
        showFrameGenCap(progress);
        menu.frameGenHint.setText(lsfg ? R.string.frame_gen_hint_lsfg : R.string.frame_gen_hint_winfg);
        if (save) {
            AllSettings.getFrameGenEngine().put(lsfg ? "lsfg" : "winfg").save();
            AllSettings.getFrameGenMultiplier().put(step + 1).save();
            AllSettings.getFrameGenFlow().put(flow).save();
            AllSettings.getFrameGenResolution().put(resolution).save();
            AllSettings.getFrameGenFpsCap().put(cap).save();
        }
        CallbackBridge.setFrameGeneration(lsfg ? step : 0, flow, FRAME_GEN_HEIGHTS[resolution],
                requestRefreshRate(step > 0), cap);
        writeVulkanFrameGenConfig(lsfg ? 0 : step, cap);
    }

    private void showFrameGenCap(int progress) {
        boolean unlimited = progress >= 19;
        mGameMenuBinding.frameGenCapLabel.setText(unlimited ? getString(R.string.frame_gen_menu_cap_unlimited)
                : getString(R.string.frame_gen_menu_cap, 30 + progress * 5));
        mGameMenuBinding.frameGenUnlimitedWarning.setVisibility(unlimited ? View.VISIBLE : View.GONE);
    }

    /** Generated frames need room on screen, so ask for the fastest mode. Returns the rate expected */
    private int requestRefreshRate(boolean fastest) {
        android.view.Display display = getWindowManager().getDefaultDisplay();
        android.view.Display.Mode current = display.getMode(), best = current;
        for (android.view.Display.Mode mode : display.getSupportedModes()) {
            if (mode.getPhysicalWidth() == current.getPhysicalWidth()
                    && mode.getPhysicalHeight() == current.getPhysicalHeight()
                    && mode.getRefreshRate() > best.getRefreshRate()) best = mode;
        }
        android.view.WindowManager.LayoutParams attributes = getWindow().getAttributes();
        attributes.preferredDisplayModeId = fastest ? best.getModeId() : 0;
        getWindow().setAttributes(attributes);
        return Math.round(fastest ? best.getRefreshRate() : current.getRefreshRate());
    }

    /** Win-FG rereads this file while the game runs */
    private void writeVulkanFrameGenConfig(int step, int cap) {
        File config = new File(PathManager.DIR_FILE, "framegen/winfg.toml");
        File folder = config.getParentFile();
        if (folder == null || (!folder.isDirectory() && !folder.mkdirs())) return;
        try (java.io.FileWriter writer = new java.io.FileWriter(config)) {
            writer.write("enabled = " + (step > 0) + "\nmultiplier = " + Math.max(2, step + 1)
                    // Without pacing the real frame replaces the generated one before it's shown
                    + "\npacing = true\nuncapped = " + (cap == 0)
                    + "\nfpscap = " + (step > 0 ? cap : 0) + "\n");
        } catch (java.io.IOException e) {
            android.util.Log.w("FrameGen", "Could not write the Vulkan frame generation config", e);
        }
    }

    private void loadControls() {
        try {
            // Load keys
            loadControlFile(minecraftVersion.getControl());
        } catch(IOException e) {
            try {
                Logging.w("MainActivity", "Unable to load the control file, loading the default now", e);
                binding.mainControlLayout.loadLayout((String) null);
            } catch (IOException ioException) {
                Tools.showError(this, ioException);
            }
        } catch (Throwable th) {
            Tools.showError(this, th);
        }
        mGameMenuWrapper.setVisibility(!hasMenuButton());
        binding.mainControlLayout.toggleControlVisible();
    }

    /** Loads a layout; ZalithLauncher 2 layouts are played by the overlay over an empty old layout. */
    private void loadControlFile(String path) throws IOException {
        mZl2Controls.hide();
        binding.mainControlLayout.loadLayout(path);
        java.io.File file = path == null ? null : new java.io.File(path);
        if (file != null && file.exists() && mZl2Controls.show(file)) {
            binding.mainControlLayout.loadLayout(new CustomControls());
        }
    }

    private boolean hasMenuButton() {
        return mZl2Controls.isActive() ? mZl2Controls.getHasMenuButton()
                : binding.mainControlLayout.hasMenuButton();
    }

    @Override
    public void onAttachedToWindow() {
        LauncherPreferences.computeNotchSize(this);
        loadControls();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (AllStaticSettings.enableGyro) mGyroControl.enable();
        CallbackBridge.nativeSetWindowAttrib(LwjglGlfwKeycode.GLFW_HOVERED, 1);
    }

    @Override
    protected void onPause() {
        mGyroControl.disable();
        if (CallbackBridge.isGrabbing()){
            sendKeyPress(LwjglGlfwKeycode.GLFW_KEY_ESCAPE);
        }
        CallbackBridge.nativeSetWindowAttrib(LwjglGlfwKeycode.GLFW_HOVERED, 0);
        super.onPause();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (mPerfHud != null) mPerfHud.refresh();
        CallbackBridge.nativeSetWindowAttrib(LwjglGlfwKeycode.GLFW_VISIBLE, 1);
    }

    @Override
    protected void onStop() {
        ScreenRecorder.stop();
        if (mPerfHud != null) mPerfHud.stop();
        if (mMenuSettingsInitListener != null) mMenuSettingsInitListener.updateRecordText();
        CallbackBridge.nativeSetWindowAttrib(LwjglGlfwKeycode.GLFW_VISIBLE, 0);
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        mMenuSettingsInitListener.closeSpinner();
        CallbackBridge.removeGrabListener(binding.mainTouchpad);
        CallbackBridge.removeGrabListener(binding.mainGameRenderView);
        getWindow().getDecorView().getViewTreeObserver().removeOnGlobalLayoutListener(this);
        ContextExecutor.clearActivity();
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);

        mGyroControl.updateOrientation();
        Tools.updateWindowSize(this);
        binding.mainGameRenderView.refreshSize();
        runOnUiThread(() -> binding.mainControlLayout.refreshControlButtonPositions());
    }

    @Override
    protected void onPostResume() {
        super.onPostResume();
        TaskExecutors.getUIHandler().postDelayed(() -> binding.mainGameRenderView.refreshSize(), 500);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == com.xvince.zenith.terracotta.TerracottaDialog.VPN_REQUEST && terracottaDialog != null) {
            terracottaDialog.onVpnResult(resultCode == Activity.RESULT_OK);
        }
        if (requestCode == 1 && resultCode == Activity.RESULT_OK) {
            try {
                binding.mainControlLayout.loadLayout((String) null);
            } catch (IOException e) {
                Logging.e("LoadLayout", Tools.printToString(e));
            }
        }
    }

    @Override
    public boolean shouldIgnoreNotch() {
        return AllSettings.getIgnoreNotch().getValue();
    }

    @Override
    public void onGlobalLayout() {
        Rect rect = new Rect();
        View decorView = getWindow().getDecorView();
        decorView.getWindowVisibleDisplayFrame(rect);

        int screenHeight = decorView.getHeight();
        if (screenHeight * 2 / 3 > rect.bottom) {
            if (!isKeyboardVisible) {
                binding.mainTouchCharInput.addTextChangedListener(mInputWatcher);
                setInputPreview(true);
            }
            isKeyboardVisible = true;
        } else if (isKeyboardVisible) {
            binding.mainTouchCharInput.removeTextChangedListener(mInputWatcher);
            setInputPreview(false);
            isKeyboardVisible = false;
        }
    }

    //使用一个输入预览框来展示用户输入的内容
    private void setInputPreview(boolean show) {
        mInputPreviewAnim.clearEntries();
        mInputPreviewAnim.apply(new AnimPlayer.Entry(binding.inputPreviewLayout, show ? Animations.FadeIn : Animations.FadeOut))
                .setOnStart(() -> binding.inputPreviewLayout.setVisibility(View.VISIBLE))
                .setOnEnd(() -> binding.inputPreviewLayout.setVisibility(show ? View.VISIBLE : View.GONE))
                .start();
    }

    public static void toggleMouse(Context ctx) {
        if (CallbackBridge.isGrabbing()) return;

        if (binding != null) {
            Toast.makeText(ctx, binding.mainTouchpad.switchState()
                            ? R.string.control_mouseon : R.string.control_mouseoff,
                    Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if(isInEditor) {
            if(event.getKeyCode() == KeyEvent.KEYCODE_BACK) {
                if(event.getAction() == KeyEvent.ACTION_DOWN) binding.mainControlLayout.askToExit(this);
                return true;
            }
            return super.dispatchKeyEvent(event);
        }
        //Without the floating button, Back is how the game menu opens. Checked before the game,
        //which would take it as Esc. A mouse sends Back for its right button, leave that alone
        if (event.getKeyCode() == KeyEvent.KEYCODE_BACK && !AllSettings.getGameMenuFloating().getValue()
                && !binding.mainTouchCharInput.isEnabled()
                && !event.isFromSource(InputDevice.SOURCE_MOUSE)
                && !event.isFromSource(InputDevice.SOURCE_MOUSE_RELATIVE)
                && !Gamepad.isGamepadEvent(event)) {
            if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) {
                if (mZl2Controls.isEditing()) mZl2Controls.requestEditorExit();
                else onClickedMenu();
            }
            return true;
        }
        boolean handleEvent;
        if(!(handleEvent = binding.mainGameRenderView.processKeyEvent(event))) {
            if (event.getKeyCode() == KeyEvent.KEYCODE_BACK && !binding.mainTouchCharInput.isEnabled()) {
                if(event.getAction() != KeyEvent.ACTION_UP) return true; // We eat it anyway
                sendKeyPress(LwjglGlfwKeycode.GLFW_KEY_ESCAPE);
                return true;
            }
        }
        return handleEvent;
    }

    private static com.xvince.zenith.ui.view.BuiltinKeyboard builtinKeyboard;

    public static void switchKeyboardState() {
        if (binding == null) return;
        if (AllSettings.getBuiltinKeyboard().getValue()) {
            if (builtinKeyboard == null || builtinKeyboard.getParent() != binding.contentFrame) {
                builtinKeyboard = com.xvince.zenith.ui.view.BuiltinKeyboard.attach(binding.contentFrame);
            }
            builtinKeyboard.toggle();
        } else {
            if (builtinKeyboard != null) builtinKeyboard.setVisibility(View.GONE);
            binding.mainTouchCharInput.switchKeyboardState();
        }
    }

    private static void setUri(Context context, String input) {
        if(input.startsWith("file:")) {
            int truncLength = 5;
            if(input.startsWith("file://")) truncLength = 7;
            input = input.substring(truncLength);
            Logging.i("MainActivity", input);

            File inputFile = new File(input);
            FileTools.shareFile(context, inputFile);
            Logging.i("In-game Share File/Folder", "Start!");
        } else {
            ZHTools.openLink(context, input, "*/*");
        }
    }

    public static void openLink(String link) {
        Context ctx = binding.mainTouchpad.getContext(); // no more better way to obtain a context statically
        ((Activity)ctx).runOnUiThread(() -> {
            try {
                setUri(ctx, link);
            } catch (Throwable th) {
                Tools.showError(ctx, th);
            }
        });
    }

    public static void querySystemClipboard() {
        TaskExecutors.runInUIThread(()->{
            ClipData clipData = GLOBAL_CLIPBOARD.getPrimaryClip();
            if(clipData == null) {
                AWTInputBridge.nativeClipboardReceived(null, null);
                return;
            }
            ClipData.Item firstClipItem = clipData.getItemAt(0);
            //TODO: coerce to HTML if the clip item is styled
            CharSequence clipItemText = firstClipItem.getText();
            if(clipItemText == null) {
                AWTInputBridge.nativeClipboardReceived(null, null);
                return;
            }
            AWTInputBridge.nativeClipboardReceived(clipItemText.toString(), "plain");
        });
    }

    public static void putClipboardData(String data, String mimeType) {
        TaskExecutors.runInUIThread(()-> {
            ClipData clipData = null;
            switch(mimeType) {
                case "text/plain":
                    clipData = ClipData.newPlainText("AWT Paste", data);
                    break;
                case "text/html":
                    clipData = ClipData.newHtmlText("AWT Paste", data, data);
            }
            if(clipData != null) GLOBAL_CLIPBOARD.setPrimaryClip(clipData);
        });
    }

    /** Presses the keys together, then releases them. Takes KeyboardDialog key indices */
    private void pressKeys(java.util.List<Integer> keycodes) {
        Task.runTask(() -> {
            keycodes.forEach(keycode -> sendKeyIndex(keycode, true));
            return null;
        }).ended(a -> {
            try {
                Thread.sleep(50);
            } catch (InterruptedException ignore) {
            }
            keycodes.forEach(keycode -> sendKeyIndex(keycode, false));
        }).execute();
    }

    private void sendKeyIndex(int index, boolean isDown) {
        int lwjglKeycode = EfficientAndroidLWJGLKeycode.getValueByIndex(index);
        if (index >= LwjglGlfwKeycode.GLFW_KEY_UNKNOWN) {
            CallbackBridge.sendKeyPress(lwjglKeycode, CallbackBridge.getCurrentMods(), isDown);
            CallbackBridge.setModifiers(lwjglKeycode, isDown);
        }
    }

    @Override
    public void onClickedMenu() {
        DrawerLayout drawerLayout = binding.mainDrawerOptions;
        View navigationView = binding.mainNavigationView;

        boolean open = drawerLayout.isDrawerOpen(navigationView);
        if (open) drawerLayout.closeDrawer(navigationView);
        else drawerLayout.openDrawer(navigationView);

        navigationView.requestLayout();
    }

    @Override
    public void exitEditor() {
        try {
            MainActivity.binding.mainControlLayout.loadLayout((CustomControls)null);
            MainActivity.binding.mainControlLayout.setModifiable(false);
            System.gc();
            loadControlFile(minecraftVersion.getControl());
            mGameMenuWrapper.setVisibility(!hasMenuButton());
        } catch (IOException e) {
            Tools.showError(this,e);
        }
        binding.mainNavigationView.removeAllViews();
        binding.mainNavigationView.addView(mGameMenuBinding.getRoot());
        isInEditor = false;
    }

    @Override
    public void onServiceConnected(ComponentName name, IBinder service) {
        binding.mainGameRenderView.start(GameService.isActive(), binding.mainTouchpad);
        GameService.setActive(true);
    }

    @Override
    public void onServiceDisconnected(ComponentName name) {

    }

    /*
     * Android 14 (or some devices, at least) seems to dispatch the the captured mouse events as trackball events
     * due to a bug(?) somewhere(????)
     */
    private boolean checkCaptureDispatchConditions(MotionEvent event) {
        int eventSource = event.getSource();
        // On my device, the mouse sends events as a relative mouse device.
        // Not comparing with == here because apparently `eventSource` is a mask that can
        // sometimes indicate multiple sources, like in the case of InputDevice.SOURCE_TOUCHPAD
        // (which is *also* an InputDevice.SOURCE_MOUSE when controlling a cursor)
        return (eventSource & InputDevice.SOURCE_MOUSE_RELATIVE) != 0 ||
                (eventSource & InputDevice.SOURCE_MOUSE) != 0;
    }

    @Override
    public boolean dispatchTrackballEvent(MotionEvent ev) {
        if(checkCaptureDispatchConditions(ev))
            return binding.mainGameRenderView.dispatchCapturedPointerEvent(ev);
        else return super.dispatchTrackballEvent(ev);
    }

    private class MenuSettingsInitListener implements View.OnClickListener, SeekBar.OnSeekBarChangeListener, CompoundButton.OnCheckedChangeListener, OnSpinnerItemSelectedListener<HotbarType>, DrawerLayout.DrawerListener {
        private final ViewGameMenuBinding binding;

        public MenuSettingsInitListener(ViewGameMenuBinding binding) {
            this.binding = binding;
            //初始化状态
            this.binding.hotbarWidth.setMax(currentDisplayMetrics.widthPixels / 2);
            this.binding.hotbarHeight.setMax(currentDisplayMetrics.heightPixels / 2);

            //初始化Seekbar的值
            MenuUtils.initSeekBarValue(this.binding.resolutionScaler, AllSettings.getResolutionRatio().getValue(), this.binding.resolutionScalerValue, "%");
            binding.resolutionScalerPreview.setText(VideoSettingsFragment.getResolutionRatioPreview(getResources(), AllSettings.getResolutionRatio().getValue()));
            MenuUtils.initSeekBarValue(this.binding.controlOpacity, AllSettings.getControlOpacity().getValue(), this.binding.controlOpacityValue, "%");
            this.binding.controlOpacity.setOnSeekBarChangeListener(this);
            this.binding.controlOpacityRemove.setOnClickListener(this);
            this.binding.controlOpacityAdd.setOnClickListener(this);
            this.binding.customResolution.setOnClickListener(this);
            showCustomResolution();
            MenuUtils.initSeekBarValue(this.binding.timeLongPressTrigger, AllSettings.getTimeLongPressTrigger().getValue(), this.binding.timeLongPressTriggerValue, "ms");
            MenuUtils.initSeekBarValue(this.binding.mouseSpeed, AllSettings.getMouseSpeed().getValue(), this.binding.mouseSpeedValue, "%");
            MenuUtils.initSeekBarValue(this.binding.cameraSensitivity, AllSettings.getCameraSensitivity().getValue(), this.binding.cameraSensitivityValue, "%");
            MenuUtils.initSeekBarValue(this.binding.gyroSensitivity, AllSettings.getGyroSensitivity().getValue(), this.binding.gyroSensitivityValue, "%");
            MenuUtils.initSeekBarValue(this.binding.hotbarHeight, AllSettings.getHotbarHeight().getValue().getValue(), this.binding.hotbarHeightValue, "px");
            MenuUtils.initSeekBarValue(this.binding.hotbarWidth, AllSettings.getHotbarWidth().getValue().getValue(), this.binding.hotbarWidthValue, "px");

            //初始化Switch的状态
            this.binding.openMemoryInfo.setChecked(AllSettings.getGameMenuShowMemory().getValue());
            this.binding.openFpsInfo.setChecked(AllSettings.getGameMenuShowFPS().getValue());
            this.binding.perfHud.setChecked(AllSettings.getPerfHud().getValue());
            this.binding.builtinKeyboard.setChecked(AllSettings.getBuiltinKeyboard().getValue());
            this.binding.disableGestures.setChecked(AllSettings.getDisableGestures().getValue());
            this.binding.disableDoubleTap.setChecked(AllSettings.getDisableDoubleTap().getValue());
            this.binding.enableGyro.setChecked(AllSettings.getEnableGyro().getValue());
            this.binding.gyroInvertX.setChecked(AllSettings.getGyroInvertX().getValue());
            this.binding.gyroInvertY.setChecked(AllSettings.getGyroInvertY().getValue());

            refreshLayoutVisible(this.binding.timeLongPressTriggerLayout, !AllSettings.getDisableGestures().getValue());
            refreshLayoutVisible(this.binding.gyroLayout, AllSettings.getEnableGyro().getValue());

            //初始化点击事件
            this.binding.forceClose.setOnClickListener(this);
            this.binding.screenRecord.setOnClickListener(this);
            updateRecordText();
            this.binding.logOutput.setOnClickListener(this);
            this.binding.sendCustomKey.setOnClickListener(this);
            this.binding.openMemoryInfo.setOnCheckedChangeListener(this);
            this.binding.openMemoryInfoLayout.setOnClickListener(this);
            this.binding.openFpsInfo.setOnCheckedChangeListener(this);
            this.binding.openFpsInfoLayout.setOnClickListener(this);
            this.binding.perfHud.setOnCheckedChangeListener(this);
            this.binding.builtinKeyboard.setOnCheckedChangeListener(this);
            this.binding.perfHudLayout.setOnClickListener(this);
            this.binding.builtinKeyboardLayout.setOnClickListener(this);
            this.binding.perfHudItems.setOnClickListener(this);
            this.binding.multiplayer.setOnClickListener(this);
            mPerfHud.bindOpacity(this.binding.perfHudOpacity, this.binding.perfHudOpacityLabel);
            bindFrameGeneration();
            com.xvince.zenith.ui.subassembly.menu.GameMenuTabs.bind(this.binding);
            bindExtraSettings(this.binding);

            this.binding.resolutionScaler.setOnSeekBarChangeListener(this);
            this.binding.resolutionScalerRemove.setOnClickListener(this);
            this.binding.resolutionScalerAdd.setOnClickListener(this);

            this.binding.disableGestures.setOnCheckedChangeListener(this);
            this.binding.disableGesturesLayout.setOnClickListener(this);

            this.binding.disableDoubleTap.setOnCheckedChangeListener(this);
            this.binding.disableDoubleTapLayout.setOnClickListener(this);

            this.binding.timeLongPressTrigger.setOnSeekBarChangeListener(this);
            this.binding.timeLongPressTriggerRemove.setOnClickListener(this);
            this.binding.timeLongPressTriggerAdd.setOnClickListener(this);

            this.binding.mouseSpeed.setOnSeekBarChangeListener(this);
            this.binding.mouseSpeedRemove.setOnClickListener(this);
            this.binding.mouseSpeedAdd.setOnClickListener(this);
            this.binding.cameraSensitivity.setOnSeekBarChangeListener(this);
            this.binding.cameraSensitivityRemove.setOnClickListener(this);
            this.binding.cameraSensitivityAdd.setOnClickListener(this);

            this.binding.customMouse.setOnClickListener(this);
            this.binding.replacementCustomcontrol.setOnClickListener(this);
            this.binding.editControl.setOnClickListener(this);

            this.binding.enableGyro.setOnCheckedChangeListener(this);
            this.binding.enableGyroLayout.setOnClickListener(this);

            this.binding.gyroSensitivity.setOnSeekBarChangeListener(this);
            this.binding.gyroSensitivityRemove.setOnClickListener(this);
            this.binding.gyroSensitivityAdd.setOnClickListener(this);

            this.binding.gyroInvertX.setOnCheckedChangeListener(this);
            this.binding.gyroInvertXLayout.setOnClickListener(this);

            this.binding.gyroInvertY.setOnCheckedChangeListener(this);
            this.binding.gyroInvertYLayout.setOnClickListener(this);

            ObjectSpinnerAdapter<HotbarType> hotbarTypeAdapter = new ObjectSpinnerAdapter<>(
                    this.binding.hotbarType,
                    hotbarType -> getString(hotbarType.getNameId())
            );
            hotbarTypeAdapter.setItems(HotbarType.getEntries());
            this.binding.hotbarType.setSpinnerAdapter(hotbarTypeAdapter);
            this.binding.hotbarType.setIsFocusable(true);
            this.binding.hotbarType.setOnSpinnerItemSelectedListener(this);
            this.binding.hotbarType.selectItemByIndex(HotbarUtils.getCurrentTypeIndex());

            this.binding.hotbarHeight.setOnSeekBarChangeListener(this);
            this.binding.hotbarHeightRemove.setOnClickListener(this);
            this.binding.hotbarHeightAdd.setOnClickListener(this);

            this.binding.hotbarWidth.setOnSeekBarChangeListener(this);
            this.binding.hotbarWidthRemove.setOnClickListener(this);
            this.binding.hotbarWidthAdd.setOnClickListener(this);
        }

        private void bindExtraSettings(ViewGameMenuBinding menu) {
            com.xvince.zenith.ui.subassembly.menu.GameMenuExtras.bind(menu, new com.xvince.zenith.ui.subassembly.menu.GameMenuExtras.Host() {
                @Override public void refreshPerfHud() {
                    mPerfHud.stop();
                    mPerfHud.refresh();
                }

                //A new button picks up its look and place
                @Override public void refreshFloatingButton() {
                    mGameMenuWrapper.setVisibility(false);
                    mGameMenuWrapper.setVisibility(!hasMenuButton());
                    mGameMenuWrapper.refreshSettingsState();
                }

                @Override public void reloadControls() {
                    try {
                        loadControlFile(PathManager.DIR_CTRLMAP_PATH
                                + "/" + MainActivity.binding.mainControlLayout.mLayoutFileName + ".json");
                    } catch (IOException e) {
                        Tools.showError(MainActivity.this, e);
                    }
                }

                @Override public void refreshMouse() {
                    MainActivity.binding.mainTouchpad.updateMouseDrawable();
                    MainActivity.binding.mainTouchpad.invalidate();
                }

                @Override public void restartGyro() {
                    mGyroControl.disable();
                    mGyroControl = new GyroControl(MainActivity.this);
                    if (AllStaticSettings.enableGyro) mGyroControl.enable();
                }
            });
        }

        private void updateRecordText() {
            binding.screenRecord.setText(ScreenRecorder.isRecording() ? R.string.record_stop : R.string.record_start);
        }

        private void toggleRecording() {
            if (ScreenRecorder.isRecording()) {
                ScreenRecorder.stop();
                updateRecordText();
                return;
            }
            boolean withMic = AllSettings.getRecordMic().getValue();
            if (withMic && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, 0);
                Toast.makeText(MainActivity.this, R.string.record_audio_permission, Toast.LENGTH_LONG).show();
                return;
            }
            int quality = Math.max(0, Math.min(ScreenRecorder.QUALITIES.length - 1, AllSettings.getRecordQuality().getValue()));
            ScreenRecorder.start(MainActivity.this, MainActivity.binding.mainGameRenderView.mSurface,
                    AllSettings.getRecordFps().getValue(), ScreenRecorder.QUALITIES[quality], withMic);
            updateRecordText();
        }

        private void dialogSendCustomKey() {
            keyboardDialog.setOnMultiKeycodeSelectListener(selectedKeycodes -> {
                pressKeys(selectedKeycodes);
            }).show();
        }

        private void showCustomResolution() {
            String value = AllSettings.getCustomResolution().getValue();
            int mode = AllSettings.getKeepAspectRatio().getValue()
                    ? R.string.custom_resolution_bars : R.string.custom_resolution_active;
            binding.customResolution.setText(value.isEmpty()
                    ? getString(R.string.custom_resolution)
                    : getString(mode, value));
        }

        private void applyResolution(String value) {
            AllSettings.getCustomResolution().put(value).save();
            showCustomResolution();
            MainActivity.binding.mainGameRenderView.refreshSize();
        }

        private void chooseResolution() {
            String[] presets = {"640x480", "800x600", "1024x768", "1280x720"};
            CharSequence[] items = {
                    getString(R.string.custom_resolution_off),
                    presets[0], presets[1], presets[2], presets[3],
                    getString(R.string.custom_resolution_enter)
            };
            new SelectOptionDialog(MainActivity.this, R.string.custom_resolution, items, which -> {
                if (which == 0) applyResolution("");
                else if (which <= presets.length) applyResolution(presets[which - 1]);
                else enterResolution();
            }, R.string.custom_resolution_keep_aspect, AllSettings.getKeepAspectRatio().getValue(), keep -> {
                AllSettings.getKeepAspectRatio().put(keep).save();
                applyResolution(AllSettings.getCustomResolution().getValue());
            }).show();
        }

        private void enterResolution() {
            new EditTextDialog.Builder(MainActivity.this)
                    .setTitle(R.string.custom_resolution)
                    .setHintText("800x600")
                    .setEditText(AllSettings.getCustomResolution().getValue())
                    .setConfirmListener((input, checked) -> {
                        int[] size = MinecraftGLSurface.parseResolution(input.getText().toString());
                        if (size == null) {
                            input.setError(getString(R.string.custom_resolution_invalid));
                            return false;
                        }
                        applyResolution(size[0] + "x" + size[1]);
                        return true;
                    })
                    .showDialog();
        }

        private void replacementCustomControls() {
            SelectControlsDialog dialog = new SelectControlsDialog(MainActivity.this, file -> {
                try {
                    loadControlFile(file.getAbsolutePath());
                    //刷新：是否隐藏菜单按钮
                    mGameMenuWrapper.setVisibility(!hasMenuButton());
                } catch (IOException ignored) {}
            });
            dialog.setTitleText(R.string.replacement_customcontrol);
            dialog.show();
        }

        private void openCustomControls() {
            if (mZl2Controls.isActive()) {
                mGameMenuWrapper.setVisibility(false);
                MainActivity.binding.mainDrawerOptions.closeDrawers();
                mZl2Controls.edit(() -> {
                    try {
                        loadControlFile(PathManager.DIR_CTRLMAP_PATH
                                + "/" + MainActivity.binding.mainControlLayout.mLayoutFileName + ".json");
                    } catch (IOException e) {
                        Tools.showError(MainActivity.this, e);
                    }
                    mGameMenuWrapper.setVisibility(!hasMenuButton());
                });
                return;
            }
            MainActivity.binding.mainControlLayout.setModifiable(true);
            MainActivity.binding.mainNavigationView.removeAllViews();
            MainActivity.binding.mainNavigationView.addView(mControlSettingsBinding.getRoot());
            mGameMenuWrapper.setVisibility(true);
            isInEditor = true;
        }

        @Override public void onClick(View v) {
            if (v == binding.forceClose) ZHTools.dialogForceClose(MainActivity.this);
            else if (v == binding.screenRecord) toggleRecording();
            else if (v == binding.logOutput) {
                MainActivity.binding.gameTip.animate().cancel();
                MainActivity.binding.gameTip.clearAnimation();
                if (MainActivity.binding.gameTip.getParent() != null) {
                    ((android.view.ViewGroup) MainActivity.binding.gameTip.getParent()).removeView(MainActivity.binding.gameTip);
                }
                MainActivity.binding.mainLoggerView.toggleViewWithAnim();
            }
            else if (v == binding.sendCustomKey) dialogSendCustomKey();
            else if (v == binding.openMemoryInfoLayout) MenuUtils.toggleSwitchState(binding.openMemoryInfo);
            else if (v == binding.openFpsInfoLayout) MenuUtils.toggleSwitchState(binding.openFpsInfo);
            else if (v == binding.perfHudLayout) MenuUtils.toggleSwitchState(binding.perfHud);
            else if (v == binding.builtinKeyboardLayout) MenuUtils.toggleSwitchState(binding.builtinKeyboard);
            else if (v == binding.perfHudItems) mPerfHud.chooseItems();
            else if (v == binding.multiplayer) {
                if (terracottaDialog == null) terracottaDialog = new com.xvince.zenith.terracotta.TerracottaDialog(MainActivity.this);
                MainActivity.binding.mainDrawerOptions.closeDrawers();
                terracottaDialog.show();
            }
            else if (v == binding.customResolution) chooseResolution();
            else if (v == binding.controlOpacityRemove) MenuUtils.adjustSeekbar(binding.controlOpacity, -1);
            else if (v == binding.controlOpacityAdd) MenuUtils.adjustSeekbar(binding.controlOpacity, 1);
            else if (v == binding.resolutionScalerRemove) MenuUtils.adjustSeekbar(binding.resolutionScaler, -1);
            else if (v == binding.resolutionScalerAdd) MenuUtils.adjustSeekbar(binding.resolutionScaler, 1);
            else if (v == binding.disableGesturesLayout) MenuUtils.toggleSwitchState(binding.disableGestures);
            else if (v == binding.disableDoubleTapLayout) MenuUtils.toggleSwitchState(binding.disableDoubleTap);
            else if (v == binding.timeLongPressTriggerRemove) MenuUtils.adjustSeekbar(binding.timeLongPressTrigger, -1);
            else if (v == binding.timeLongPressTriggerAdd) MenuUtils.adjustSeekbar(binding.timeLongPressTrigger, 1);
            else if (v == binding.mouseSpeedRemove) MenuUtils.adjustSeekbar(binding.mouseSpeed, -1);
            else if (v == binding.mouseSpeedAdd) MenuUtils.adjustSeekbar(binding.mouseSpeed, 1);
            else if (v == binding.cameraSensitivityRemove) MenuUtils.adjustSeekbar(binding.cameraSensitivity, -1);
            else if (v == binding.cameraSensitivityAdd) MenuUtils.adjustSeekbar(binding.cameraSensitivity, 1);
            else if (v == binding.customMouse) new SelectMouseDialog(MainActivity.this, () -> MainActivity.binding.mainTouchpad.updateMouseDrawable()).show();
            else if (v == binding.replacementCustomcontrol) replacementCustomControls();
            else if (v == binding.editControl) openCustomControls();
            else if (v == binding.enableGyroLayout) MenuUtils.toggleSwitchState(binding.enableGyro);
            else if (v == binding.gyroSensitivityRemove) MenuUtils.adjustSeekbar(binding.gyroSensitivity, -1);
            else if (v == binding.gyroSensitivityAdd) MenuUtils.adjustSeekbar(binding.gyroSensitivity, 1);
            else if (v == binding.gyroInvertXLayout) MenuUtils.toggleSwitchState(binding.gyroInvertX);
            else if (v == binding.gyroInvertYLayout) MenuUtils.toggleSwitchState(binding.gyroInvertY);
            else if (v == binding.hotbarWidthRemove) MenuUtils.adjustSeekbar(binding.hotbarWidth, -1);
            else if (v == binding.hotbarWidthAdd) MenuUtils.adjustSeekbar(binding.hotbarWidth, 1);
            else if (v == binding.hotbarHeightRemove) MenuUtils.adjustSeekbar(binding.hotbarHeight, -1);
            else if (v == binding.hotbarHeightAdd) MenuUtils.adjustSeekbar(binding.hotbarHeight, 1);
        }

        @Override
        @SuppressLint("SetTextI18n")
        public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
            updateSeekbarValue(s, !fromUser);
        }
        @Override public void onStartTrackingTouch(SeekBar s) {}
        @Override public void onStopTrackingTouch(SeekBar s) {
            updateSeekbarValue(s, true);
        }

        private void updateSeekbarValue(SeekBar seekbar, boolean saveValue) {
            int progress = seekbar == null ? 0 : seekbar.getProgress();

            if (seekbar == binding.controlOpacity) {
                AllSettings.getControlOpacity().put(progress).save();

                MenuUtils.updateSeekbarValue(progress, binding.controlOpacityValue, "%");
                MainActivity.binding.mainControlLayout.refreshControlOpacity();
            } else if (seekbar == binding.resolutionScaler) {
                if (saveValue) AllSettings.getResolutionRatio().put(progress).save();

                MenuUtils.updateSeekbarValue(progress, binding.resolutionScalerValue, "%");
                binding.resolutionScalerPreview.setText(VideoSettingsFragment.getResolutionRatioPreview(getResources(), progress));

                AllStaticSettings.scaleFactor = progress / 100f;
                MainActivity.binding.mainGameRenderView.refreshSize();
            } else if (seekbar == binding.timeLongPressTrigger) {
                if (saveValue) AllSettings.getTimeLongPressTrigger().put(progress).save();

                MenuUtils.updateSeekbarValue(progress, binding.timeLongPressTriggerValue, "ms");
                AllStaticSettings.timeLongPressTrigger = progress;
            } else if (seekbar == binding.mouseSpeed) {
                if (saveValue) AllSettings.getMouseSpeed().put(progress).save();

                MenuUtils.updateSeekbarValue(progress, binding.mouseSpeedValue, "%");
            } else if (seekbar == binding.cameraSensitivity) {
                if (saveValue) AllSettings.getCameraSensitivity().put(progress).save();

                MenuUtils.updateSeekbarValue(progress, binding.cameraSensitivityValue, "%");
            } else if (seekbar == binding.gyroSensitivity) {
                if (saveValue) AllSettings.getGyroSensitivity().put(progress).save();

                MenuUtils.updateSeekbarValue(progress, binding.gyroSensitivityValue, "%");
                AllStaticSettings.gyroSensitivity = progress;
            } else if (seekbar == binding.hotbarWidth) {
                if (saveValue) AllSettings.getHotbarWidth().getValue().put(progress).save();

                MenuUtils.updateSeekbarValue(progress, binding.hotbarWidthValue, "px");
                EventBus.getDefault().post(new HotbarChangeEvent(progress, binding.hotbarHeight.getProgress()));
            } else if (seekbar == binding.hotbarHeight) {
                if (saveValue) AllSettings.getHotbarHeight().getValue().put(progress).save();

                MenuUtils.updateSeekbarValue(progress, binding.hotbarHeightValue, "px");
                EventBus.getDefault().post(new HotbarChangeEvent(binding.hotbarWidth.getProgress(), progress));
            }
        }

        @Override public void onCheckedChanged(CompoundButton v, boolean isChecked) {
            if (v == binding.openMemoryInfo) {
                AllSettings.getGameMenuShowMemory().put(isChecked).save();
                mGameMenuWrapper.refreshSettingsState();
            } else if (v == binding.perfHud) {
                AllSettings.getPerfHud().put(isChecked).save();
                mPerfHud.refresh();
            } else if (v == binding.builtinKeyboard) {
                AllSettings.getBuiltinKeyboard().put(isChecked).save();
                if (!isChecked && builtinKeyboard != null) builtinKeyboard.setVisibility(View.GONE);
            } else if (v == binding.openFpsInfo) {
                AllSettings.getGameMenuShowFPS().put(isChecked).save();
                mGameMenuWrapper.refreshSettingsState();
            } else if (v == binding.disableGestures) {
                refreshLayoutVisible(binding.timeLongPressTriggerLayout, !isChecked);
                AllSettings.getDisableGestures().put(isChecked).save();
            } else if (v == binding.disableDoubleTap) {
                AllSettings.getDisableDoubleTap().put(isChecked).save();
                AllStaticSettings.disableDoubleTap = isChecked;
            } else if (v == binding.enableGyro) {
                refreshLayoutVisible(binding.gyroLayout, isChecked);
                AllSettings.getEnableGyro().put(isChecked).save();
                //刷新陀螺仪的启用状态
                AllStaticSettings.enableGyro = isChecked;
                mGyroControl.updateOrientation();
                if (isChecked) mGyroControl.enable();
                else mGyroControl.disable();
            } else if (v == binding.gyroInvertX) {
                AllSettings.getGyroInvertX().put(isChecked).save();
                AllStaticSettings.gyroInvertX = isChecked;
            } else if (v == binding.gyroInvertY) {
                AllSettings.getGyroInvertY().put(isChecked).save();
                AllStaticSettings.gyroInvertY = isChecked;
            }
        }

        /**
         * 刷新View的可见状态
         */
        private void refreshLayoutVisible(View view, boolean visible) {
            view.setVisibility(visible ? View.VISIBLE : View.GONE);
        }

        @Override public void onItemSelected(int i, @Nullable HotbarType t, int i1, HotbarType t1) {
            if (t1 == HotbarType.AUTO) {
                binding.hotbarWidthLayout.setVisibility(View.GONE);
                binding.hotbarHeightLayout.setVisibility(View.GONE);
            } else if (t1 == HotbarType.MANUALLY) {
                binding.hotbarWidthLayout.setVisibility(View.VISIBLE);
                binding.hotbarHeightLayout.setVisibility(View.VISIBLE);
                binding.hotbarWidth.setProgress(AllSettings.getHotbarWidth().getValue().getValue());
                binding.hotbarHeight.setProgress(AllSettings.getHotbarHeight().getValue().getValue());
            }

            AllSettings.getHotbarType().put(t1.getValueName()).save();
            EventBus.getDefault().post(new RefreshHotbarEvent());
        }
        @Override public void onDrawerSlide(@NonNull View drawerView, float slideOffset) {}
        @Override public void onDrawerOpened(@NonNull View drawerView) {}
        @Override public void onDrawerClosed(@NonNull View drawerView) {}
        @Override public void onDrawerStateChanged(int newState) {
            //需要在菜单状态改变的时候，关闭Hotbar类型的Spinner，这个库并没有自动关闭的功能，所以需要这么做
            //关掉！关掉！一定要关掉！
            closeSpinner();
        }

        public void closeSpinner() {
            binding.hotbarType.dismiss();
            binding.frameGenEngine.dismiss();
        }
    }
}
