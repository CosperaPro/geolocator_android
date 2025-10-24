package com.baseflow.geolocator;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.IBinder;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.baseflow.geolocator.location.GeolocationManager;
import com.baseflow.geolocator.location.LocationAccuracyManager;
import com.baseflow.geolocator.permission.PermissionManager;

import io.flutter.Log;
import io.flutter.embedding.engine.plugins.FlutterPlugin;
import io.flutter.embedding.engine.plugins.activity.ActivityAware;
import io.flutter.embedding.engine.plugins.activity.ActivityPluginBinding;

/**
 * GeolocatorPlugin
 *
 * Modernized version compatible with Flutter Embedding V2.
 * Removed all references to the deprecated PluginRegistry.Registrar API.
 */
public class GeolocatorPlugin implements FlutterPlugin, ActivityAware {

  private static final String TAG = "FlutterGeolocator";

  private final PermissionManager permissionManager;
  private final GeolocationManager geolocationManager;
  private final LocationAccuracyManager locationAccuracyManager;

  @Nullable private GeolocatorLocationService foregroundLocationService;
  @Nullable private MethodCallHandlerImpl methodCallHandler;
  @Nullable private StreamHandlerImpl streamHandler;
  @Nullable private LocationServiceHandlerImpl locationServiceHandler;

  @Nullable private ActivityPluginBinding pluginBinding;

  private final ServiceConnection serviceConnection =
          new ServiceConnection() {
            @Override
            public void onServiceConnected(ComponentName name, IBinder service) {
              Log.d(TAG, "Geolocator foreground service connected");
              if (service instanceof GeolocatorLocationService.LocalBinder) {
                initialize(((GeolocatorLocationService.LocalBinder) service).getLocationService());
              }
            }

            @Override
            public void onServiceDisconnected(ComponentName name) {
              Log.d(TAG, "Geolocator foreground service disconnected");
              if (foregroundLocationService != null) {
                foregroundLocationService.setActivity(null);
                foregroundLocationService = null;
              }
            }
          };

  public GeolocatorPlugin() {
    permissionManager = new PermissionManager();
    geolocationManager = new GeolocationManager();
    locationAccuracyManager = new LocationAccuracyManager();
  }

  @Override
  public void onAttachedToEngine(@NonNull FlutterPluginBinding flutterPluginBinding) {
    Log.d(TAG, "GeolocatorPlugin attached to engine");

    Context context = flutterPluginBinding.getApplicationContext();

    methodCallHandler = new MethodCallHandlerImpl(
            permissionManager, geolocationManager, locationAccuracyManager);
    methodCallHandler.startListening(context, flutterPluginBinding.getBinaryMessenger());

    streamHandler = new StreamHandlerImpl(permissionManager);
    streamHandler.startListening(context, flutterPluginBinding.getBinaryMessenger());

    locationServiceHandler = new LocationServiceHandlerImpl();
    locationServiceHandler.setContext(context);
    locationServiceHandler.startListening(context, flutterPluginBinding.getBinaryMessenger());

    bindForegroundService(context);
  }

  @Override
  public void onDetachedFromEngine(@NonNull FlutterPluginBinding binding) {
    Log.d(TAG, "GeolocatorPlugin detached from engine");
    unbindForegroundService(binding.getApplicationContext());
    dispose();
  }

  @Override
  public void onAttachedToActivity(@NonNull ActivityPluginBinding binding) {
    Log.d(TAG, "Attaching Geolocator to activity");
    this.pluginBinding = binding;

    registerListeners();

    if (methodCallHandler != null) {
      methodCallHandler.setActivity(binding.getActivity());
    }
    if (streamHandler != null) {
      streamHandler.setActivity(binding.getActivity());
    }
    if (foregroundLocationService != null) {
      foregroundLocationService.setActivity(binding.getActivity());
    }
  }

  @Override
  public void onDetachedFromActivityForConfigChanges() {
    onDetachedFromActivity();
  }

  @Override
  public void onReattachedToActivityForConfigChanges(@NonNull ActivityPluginBinding binding) {
    onAttachedToActivity(binding);
  }

  @Override
  public void onDetachedFromActivity() {
    Log.d(TAG, "Detaching Geolocator from activity");
    deregisterListeners();

    if (methodCallHandler != null) {
      methodCallHandler.setActivity(null);
    }
    if (streamHandler != null) {
      streamHandler.setActivity(null);
    }
    if (foregroundLocationService != null) {
      foregroundLocationService.setActivity(null);
    }

    pluginBinding = null;
  }

  private void registerListeners() {
    if (pluginBinding != null) {
      pluginBinding.addActivityResultListener(geolocationManager);
      pluginBinding.addRequestPermissionsResultListener(permissionManager);
    }
  }

  private void deregisterListeners() {
    if (pluginBinding != null) {
      pluginBinding.removeActivityResultListener(geolocationManager);
      pluginBinding.removeRequestPermissionsResultListener(permissionManager);
    }
  }

  private void bindForegroundService(Context context) {
    Log.d(TAG, "Binding to Geolocator foreground service");
    context.bindService(
            new Intent(context, GeolocatorLocationService.class),
            serviceConnection,
            Context.BIND_AUTO_CREATE);
  }

  private void unbindForegroundService(Context context) {
    Log.d(TAG, "Unbinding from Geolocator foreground service");
    if (foregroundLocationService != null) {
      foregroundLocationService.flutterEngineDisconnected();
    }
    try {
      context.unbindService(serviceConnection);
    } catch (IllegalArgumentException e) {
      Log.w(TAG, "Service not bound or already unbound");
    }
  }

  private void initialize(GeolocatorLocationService service) {
    Log.d(TAG, "Initializing Geolocator services");
    foregroundLocationService = service;
    foregroundLocationService.flutterEngineConnected();

    if (streamHandler != null) {
      streamHandler.setForegroundLocationService(service);
    }
  }

  private void dispose() {
    Log.d(TAG, "Disposing Geolocator services");

    if (methodCallHandler != null) {
      methodCallHandler.stopListening();
      methodCallHandler.setActivity(null);
      methodCallHandler = null;
    }

    if (streamHandler != null) {
      streamHandler.stopListening();
      streamHandler.setForegroundLocationService(null);
      streamHandler = null;
    }

    if (locationServiceHandler != null) {
      locationServiceHandler.setContext(null);
      locationServiceHandler.stopListening();
      locationServiceHandler = null;
    }

    if (foregroundLocationService != null) {
      foregroundLocationService.setActivity(null);
    }
  }
}
