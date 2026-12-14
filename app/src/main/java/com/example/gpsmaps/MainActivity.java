package com.example.gpsmaps;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.drawable.Drawable;
import android.location.Criteria;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Bundle;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import org.osmdroid.config.Configuration;
import org.osmdroid.tileprovider.tilesource.XYTileSource;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;

import org.osmdroid.events.MapEventsReceiver;
import org.osmdroid.views.overlay.MapEventsOverlay;

import android.content.Intent;

public class MainActivity extends AppCompatActivity {

    private static final int PERMISSION_REQUEST_CODE = 100; // kod zapytania o uprawnienia

    // pola / widoki
    private LocationManager locationManager;
    private TextView tvProvider, tvLatitude, tvLongitude, tvGpsStatus, tvInternetStatus;
    private SwipeRefreshLayout swipeRefreshLayout;
    private MapView mapView;
    private com.google.android.material.navigationrail.NavigationRailView navigationRail;
    private Marker marker;

    // listener GPS
    private final LocationListener locationListener = new LocationListener() {
        @Override
        public void onLocationChanged(@NonNull Location location) {
            tvLatitude.setText("Latitude: " + location.getLatitude());
            tvLongitude.setText("Longitude: " + location.getLongitude());
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // konfiguracja osmdroid
        Configuration.getInstance().load(getApplicationContext(),
                android.preference.PreferenceManager.getDefaultSharedPreferences(getApplicationContext()));
        Configuration.getInstance().setUserAgentValue("GpsMapsApp");

        setContentView(R.layout.activity_main); // layout

        // bindowanie widoków
        tvProvider = findViewById(R.id.tvProvider);
        tvLatitude = findViewById(R.id.tvLatitude);
        tvLongitude = findViewById(R.id.tvLongitude);
        tvGpsStatus = findViewById(R.id.tvGpsStatus);
        tvInternetStatus = findViewById(R.id.tvInternetStatus);
        swipeRefreshLayout = findViewById(R.id.swipeRefreshLayout);
        mapView = findViewById(R.id.mapView);
        navigationRail = findViewById(R.id.navigationRail);

        locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);

        // swipe-to-refresh
        swipeRefreshLayout.setOnRefreshListener(() -> {
            sprawdzUprawnienieIUruchomLokalizacje();
            sprawdzGpsIInternet();
            swipeRefreshLayout.setRefreshing(false);
        });

        skonfigurujMape();
        navigationRail.setOnItemSelectedListener(item -> {
            if (item.getItemId() == R.id.nav_location) {
                pokazAktualnaLokalizacjeNaMapie();
                return true;
            } else if (item.getItemId() == R.id.nav_share) {
                udostepnijLokalizacje();
                return true;
            }
            return true;
        });
        sprawdzUprawnienieIUruchomLokalizacje();
        sprawdzGpsIInternet();
    }

    // konfiguracja mapy
    private void skonfigurujMape() {
        XYTileSource cyclOSM = new XYTileSource(
                "CyclOSM",
                0, 20, 256, ".png",
                new String[]{
                        "https://a.tile-cyclosm.openstreetmap.fr/cyclosm/",
                        "https://b.tile-cyclosm.openstreetmap.fr/cyclosm/",
                        "https://c.tile-cyclosm.openstreetmap.fr/cyclosm/"
                },
                "© OpenStreetMap contributors, CyclOSM"
        );
        mapView.setTileSource(cyclOSM);
        mapView.setMultiTouchControls(true);

        GeoPoint point = new GeoPoint(53.0106, 18.6056);
        mapView.getController().setZoom(15.0);
        mapView.getController().setCenter(point);

        // klik na mapie ustawia marker w tym miejscu
        MapEventsReceiver mapEventsReceiver = new MapEventsReceiver() {
            @Override
            public boolean singleTapConfirmedHelper(GeoPoint p) {
                marker.setPosition(p);
                mapView.invalidate();
                return true;
            }

            @Override
            public boolean longPressHelper(GeoPoint p) {
                return false;
            }
        };
        mapView.getOverlays().add(new MapEventsOverlay(mapEventsReceiver));

        // pinezka
        marker = new Marker(mapView);
        marker.setPosition(point);
        marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);

        Drawable icon = ContextCompat.getDrawable(this, org.osmdroid.library.R.drawable.marker_default);
        if (icon != null) {
            icon.mutate();
            icon.setColorFilter(Color.RED, PorterDuff.Mode.SRC_IN);
            marker.setIcon(icon);
        }

        mapView.getOverlays().add(marker);
    }

    // lokalizacja na mapie
    private void pokazAktualnaLokalizacjeNaMapie() {
        if (!maUprawnienieLokalizacji()) {
            sprawdzUprawnienieIUruchomLokalizacje();
            return;
        }
        Location location = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER);
        if (location == null) {
            location = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
        }
        if (location != null) {
            GeoPoint point = new GeoPoint(location.getLatitude(), location.getLongitude());
            marker.setPosition(point);
            mapView.getController().animateTo(point);
            mapView.invalidate();
        }
    }

    // udostępnianie lokalizacji
    private void udostepnijLokalizacje() {
        if (marker == null) return;

        GeoPoint p = marker.getPosition();
        String tekst = "Moja lokalizacja: " + p.getLatitude() + ", " + p.getLongitude();

        Intent shareIntent = new Intent(Intent.ACTION_SEND);
        shareIntent.setType("text/plain");
        shareIntent.putExtra(Intent.EXTRA_TEXT, tekst);
        startActivity(Intent.createChooser(shareIntent, "Udostępnij lokalizację"));
    }

    private boolean maUprawnienieLokalizacji() {
        return ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    // zapytanie o uprawnienie GPS
    private void sprawdzUprawnienieIUruchomLokalizacje() {
        if (maUprawnienieLokalizacji()) {
            rozpocznijAktualizacjeLokalizacji();
        } else {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.ACCESS_FINE_LOCATION},
                    PERMISSION_REQUEST_CODE);
        }
    }

    // start nasłuchiwania GPS
    @SuppressLint("MissingPermission")
    private void rozpocznijAktualizacjeLokalizacji() {
        Criteria criteria = new Criteria();
        String provider = locationManager.getBestProvider(criteria, true);
        if (provider == null) {
            tvProvider.setText("Best provider: none");
            return;
        }
        tvProvider.setText("Best provider: " + provider);

        if (maUprawnienieLokalizacji()) {
            locationManager.requestLocationUpdates(provider, 2000, 1, locationListener);

            Location lastKnown = locationManager.getLastKnownLocation(provider);
            if (lastKnown != null) {
                tvLatitude.setText("Latitude: " + lastKnown.getLatitude());
                tvLongitude.setText("Longitude: " + lastKnown.getLongitude());
            }
        }
    }

    // status GPS / internetu
    private void sprawdzGpsIInternet() {
        boolean gpsEnabled = locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER);
        tvGpsStatus.setText("GPS: " + (gpsEnabled ? "ON" : "OFF"));
        tvGpsStatus.setTextColor(gpsEnabled ? Color.GREEN : Color.RED);

        ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        boolean internetEnabled = false;
        if (cm != null) {
            NetworkCapabilities capabilities = cm.getNetworkCapabilities(cm.getActiveNetwork());
            internetEnabled = capabilities != null
                    && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        }
        tvInternetStatus.setText("Internet: " + (internetEnabled ? "ON" : "OFF"));
        tvInternetStatus.setTextColor(internetEnabled ? Color.GREEN : Color.RED);
    }

    // odpowiedź na zapytanie o uprawnienia
    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_REQUEST_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                rozpocznijAktualizacjeLokalizacji();
            }
        }
    }

    // cykl życia - mapa
    @Override
    protected void onResume() {
        super.onResume();
        if (mapView != null) {
            mapView.onResume();
        }
        sprawdzGpsIInternet();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (mapView != null) {
            mapView.onPause();
        }
    }
}