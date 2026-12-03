package net.ifeu.library.UCE;


import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Looper;
import android.util.Log;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.ref.WeakReference;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Deque;
import java.util.Locale;

	/**
	 * <b></b>
	 * <p>This class is used to </p>
	 * Created by Rohit.
	 */
	public final class UCEHandler {
	    static final String EXTRA_STACK_TRACE = "EXTRA_STACK_TRACE";
	    static final String EXTRA_ACTIVITY_LOG = "EXTRA_ACTIVITY_LOG";
	    private final static String TAG = "net.ifeu.edicards";
	    private static final String UCE_HANDLER_PACKAGE_NAME = "net.ifeu.edicards";
	    private static final String DEFAULT_HANDLER_PACKAGE_NAME = "com.android.internal.os";
	    private static final int MAX_STACK_TRACE_SIZE = 131071; //128 KB - 1
	    private static final int MAX_ACTIVITIES_IN_LOG = 50;
	    private static final String SHARED_PREFERENCES_FILE = "uceh_preferences";
	    private static final String SHARED_PREFERENCES_FIELD_TIMESTAMP = "last_crash_timestamp";
	    private static final Deque<String> activityLog = new ArrayDeque<String>(MAX_ACTIVITIES_IN_LOG);
	    static String COMMA_SEPARATED_EMAIL_ADDRESSES;
	    @SuppressLint("StaticFieldLeak")
	    private static Application application;
	    private static boolean isInBackground = true;
	    private static boolean isBackgroundMode;
	    private static boolean isUCEHEnabled;
	    private static boolean isTrackActivitiesEnabled;
	    private static WeakReference<Activity> lastActivityCreated = new WeakReference<Activity>(null);

	    UCEHandler(Builder builder) {
	        isUCEHEnabled = builder.isUCEHEnabled;
	        isTrackActivitiesEnabled = builder.isTrackActivitiesEnabled;
	        isBackgroundMode = builder.isBackgroundModeEnabled;
	        COMMA_SEPARATED_EMAIL_ADDRESSES = builder.commaSeparatedEmailAddresses;
	        setUCEHandler(builder.context);
	    }

	    /** true si la excepción se ha producido dentro de la librería de la impresora Woosim. */
	    private static boolean isFromWoosimSdk(Throwable throwable) {
	        for (Throwable t = throwable; t != null; t = t.getCause()) {
	            StackTraceElement[] stack = t.getStackTrace();
	            if (stack != null && stack.length > 0 && stack[0].getClassName().startsWith("com.woosim.")) {
	                return true;
	            }
	            if (t.getCause() == t) break;
	        }
	        return false;
	    }

	    private static void setUCEHandler(final Context context) {
	        try {
	            if (context != null) {
	                final Thread.UncaughtExceptionHandler oldHandler = Thread.getDefaultUncaughtExceptionHandler();
	                if (oldHandler != null && oldHandler.getClass().getName().startsWith(UCE_HANDLER_PACKAGE_NAME)) {
	                } else {
	                    if (oldHandler != null && !oldHandler.getClass().getName().startsWith(DEFAULT_HANDLER_PACKAGE_NAME)) {
	                    }
	                    application = (Application) context.getApplicationContext();
	                    //Setup UCE Handler.
	                    Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
	                        @Override
	                        public void uncaughtException(Thread thread, final Throwable throwable) {
	                            // La librería de la impresora Woosim (woosimprinter_bt.jar) tiene un hilo
	                            // propio que lee lo que envía la impresora. Si recibe un byte 0x02 sin
	                            // datos detrás, calcula un tamaño -1 y lanza NegativeArraySizeException.
	                            // No podemos corregir la librería: solo muere ese hilo, así que lo
	                            // registramos y evitamos cerrar la app. La siguiente impresión reconecta.
	                            if (thread != Looper.getMainLooper().getThread() && isFromWoosimSdk(throwable)) {
	                                Log.e(TAG, "Error interno de la librería Woosim ignorado (hilo " + thread.getName() + ")", throwable);
	                                return;
	                            }
	                            if (isUCEHEnabled) {
	                            	if (throwable.toString().contains("@Custom"))
	                            		return;
	                                if (hasCrashedInTheLastSeconds(application)) {
	                                    if (oldHandler != null) {
	                                        oldHandler.uncaughtException(thread, throwable);
	                                        return;
	                                    }
	                                } else {
	                                    setLastCrashTimestamp(application, new Date().getTime());
	                                    if (!isInBackground || isBackgroundMode) {
	                                        final Intent intent = new Intent(application, UCEDefaultActivity.class);

	                                        StringWriter sw = new StringWriter();
	                                        PrintWriter pw = new PrintWriter(sw);
	                                        throwable.printStackTrace(pw);
	                                        String stackTraceString = sw.toString();
	                                        if (stackTraceString.length() > MAX_STACK_TRACE_SIZE) {
	                                            String disclaimer = " [stack trace too large]";
	                                            stackTraceString = stackTraceString.substring(0, MAX_STACK_TRACE_SIZE - disclaimer.length()) + disclaimer;
	                                        }		
	                                        intent.putExtra(EXTRA_STACK_TRACE, stackTraceString);
	                                        if (isTrackActivitiesEnabled) {
	                                            StringBuilder activityLogStringBuilder = new StringBuilder();
	                                            while (!activityLog.isEmpty()) {
	                                                activityLogStringBuilder.append(activityLog.poll());
	                                            }
	                                            intent.putExtra(EXTRA_ACTIVITY_LOG, activityLogStringBuilder.toString());
	                                        }
	                                        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
	                                        

	                                		application.startActivity(intent);
	                                    } else {
	                                        if (oldHandler != null) {
	                                            oldHandler.uncaughtException(thread, throwable);
	                                            return;
	                                        }
	                                        //If it is null (should not be), we let it continue and kill the process or it will be stuck
	                                    }
	                                }
	                                final Activity lastActivity = lastActivityCreated.get();
	                                if (lastActivity != null) {
	                                    lastActivity.finish();
	                                    lastActivityCreated.clear();
	                                }
	                                killCurrentProcess();
	                            } else if (oldHandler != null) {
	                                //Pass control to old uncaught exception handler
	                                oldHandler.uncaughtException(thread, throwable);
	                            }
	                        }
	                    });
	                    application.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
	                        final DateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
	                        int currentlyStartedActivities = 0;

	                        @Override
	                        public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
	                            if (activity.getClass() != UCEDefaultActivity.class) {
	                                lastActivityCreated = new WeakReference<Activity>(activity);
	                            }
	                            if (isTrackActivitiesEnabled) {
	                                activityLog.add(dateFormat.format(new Date()) + ": " + activity.getClass().getSimpleName() + " created\n");
	                            }
	                        }

	                        @Override
	                        public void onActivityStarted(Activity activity) {
	                            currentlyStartedActivities++;
	                            isInBackground = (currentlyStartedActivities == 0);
	                        }

	                        @Override
	                        public void onActivityResumed(Activity activity) {
	                            if (isTrackActivitiesEnabled) {
	                                activityLog.add(dateFormat.format(new Date()) + ": " + activity.getClass().getSimpleName() + " resumed\n");
	                            }
	                        }

	                        @Override
	                        public void onActivityPaused(Activity activity) {
	                            if (isTrackActivitiesEnabled) {
	                                activityLog.add(dateFormat.format(new Date()) + ": " + activity.getClass().getSimpleName() + " paused\n");
	                            }
	                        }

	                        @Override
	                        public void onActivityStopped(Activity activity) {
	                            currentlyStartedActivities--;
	                            isInBackground = (currentlyStartedActivities == 0);
	                        }

	                        @Override
	                        public void onActivitySaveInstanceState(Activity activity, Bundle outState) {
	                        }

	                        @Override
	                        public void onActivityDestroyed(Activity activity) {
	                            if (isTrackActivitiesEnabled) {
	                                activityLog.add(dateFormat.format(new Date()) + ": " + activity.getClass().getSimpleName() + " destroyed\n");
	                            }
	                        }
	                    });
	                }
	            }
	        } catch (Throwable throwable) {
	        }
	    }

	    /**
	     * INTERNAL method that tells if the app has crashed in the last seconds.
	     * This is used to avoid restart loops.
	     *
	     * @return true if the app has crashed in the last seconds, false otherwise.
	     */
	    private static boolean hasCrashedInTheLastSeconds(Context context) {
	        long lastTimestamp = getLastCrashTimestamp(context);
	        long currentTimestamp = new Date().getTime();
	        return (lastTimestamp <= currentTimestamp && currentTimestamp - lastTimestamp < 3000);
	    }

	    @SuppressLint("ApplySharedPref")
	    private static void setLastCrashTimestamp(Context context, long timestamp) {
	        context.getSharedPreferences(SHARED_PREFERENCES_FILE, Context.MODE_PRIVATE).edit().putLong(SHARED_PREFERENCES_FIELD_TIMESTAMP, timestamp).commit();
	    }

	    private static void killCurrentProcess() {
	        android.os.Process.killProcess(android.os.Process.myPid());
	        System.exit(10);
	    }

	    private static long getLastCrashTimestamp(Context context) {
	        return context.getSharedPreferences(SHARED_PREFERENCES_FILE, Context.MODE_PRIVATE).getLong(SHARED_PREFERENCES_FIELD_TIMESTAMP, -1);
	    }

	    static void closeApplication(Activity activity) {
	        activity.finish();
	        killCurrentProcess();
	    }

	    public static class Builder {
	        final private Context context;
	        private boolean isUCEHEnabled = true;
	        private String commaSeparatedEmailAddresses;
	        private boolean isTrackActivitiesEnabled = false;
	        private boolean isBackgroundModeEnabled = true;

	        public Builder(Context context) {
	            this.context = context;
	        }

	        public Builder setUCEHEnabled(boolean isUCEHEnabled) {
	            this.isUCEHEnabled = isUCEHEnabled;
	            return this;
	        }

	        public Builder setTrackActivitiesEnabled(boolean isTrackActivitiesEnabled) {
	            this.isTrackActivitiesEnabled = isTrackActivitiesEnabled;
	            return this;
	        }

	        public Builder setBackgroundModeEnabled(boolean isBackgroundModeEnabled) {
	            this.isBackgroundModeEnabled = isBackgroundModeEnabled;
	            return this;
	        }

	        public Builder addCommaSeparatedEmailAddresses(String commaSeparatedEmailAddresses) {
	            this.commaSeparatedEmailAddresses = (commaSeparatedEmailAddresses != null) ? commaSeparatedEmailAddresses : "";
	            return this;
	        }

	        public UCEHandler build() {
	            return new UCEHandler(this);
	        }
	    }

}
