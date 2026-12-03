package net.ifeu.edicards;

import android.app.ProgressDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.support.v4.app.Fragment;
import android.support.v4.content.LocalBroadcastManager;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import net.ifeu.edicards.Application.AppConfig;
import net.ifeu.edicards.Constants.ConstantsEndpoints;
import net.ifeu.edicards.Constants.ConstantsTypes;
import net.ifeu.edicards.DataTier.CiudadVendedor;
import net.ifeu.edicards.DataTier.Cliente;
import net.ifeu.edicards.DataTier.Factories.Factory;
import net.ifeu.edicards.DataTier.RutaGenerada;
import net.ifeu.edicards.Services.RouteGeneratorService;
import net.ifeu.edicards.Services.RouteGenerationCallback;
import net.ifeu.edicards.Services.ExportToExcelService;
import net.ifeu.library.Utils.MessageBox.MessageBoxType;

import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.LatLngBounds;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.gms.maps.model.PolylineOptions;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;

public class RutasViewerFragment extends Fragment {

	public static final String ACTION_ZONA_ASIGNADA = "net.ifeu.edicards.ZONA_ASIGNADA";

	// Constantes para colorear items según antigüedad de visita
	private static final int DIAS_VISITA_MUY_RECIENTE = 15;  // Verde intenso
	private static final int DIAS_VISITA_RECIENTE = 30;      // Verde claro
	private static final int DIAS_VISITA_MEDIA = 60;         // Amarillo (2 meses)
	private static final int DIAS_VISITA_ANTIGUA = 90;       // Naranja (3 meses)
	// Más de 90 días = Rojo

	// Tramos intermedios bien diferenciados (antes #FFB74D y #FF9800, que con transparencia se veían iguales):
	// - Amarillo claro
	// - Naranja oscuro
	private static final int COLOR_VISITA_AMARILLO = 0xFFFFEB3B;
	private static final int COLOR_VISITA_NARANJA_OSCURO = 0xFFEF6C00;

	private AppConfig app;
	private ListView listViewRutas;
	private List<RutaGenerada> rutaActual;  // Lista original completa
	private List<RutaGenerada> rutaFiltrada;  // Lista filtrada por búsqueda
	private RutaAdapter adapter;
	private Button btnRegenerarRuta;
	private Button btnLimpiarCoordenadas;
	private Button btnExportarExcel;
	private Button btnGestionarZonas;
	private Button btnEstadoClientes;
	private Button btnCiudadBase;
	private TextView lblFechaGeneracion;
	private TextView lblTotalClientes;
	private android.widget.Spinner spinnerOrdenacion;
	private android.widget.EditText txtBuscador;
	private Button btnLimpiarBusqueda;
	private Button btnFiltroFavoritos;
	private boolean mostrarSoloFavoritos = false;

	// Google Maps
	private Button btnToggleMapa;
	private View mapContainer;
	private GoogleMap googleMap;
	private boolean mostrandoMapa = false;

	// Toggle controles
	private Button btnToggleControles;
	private View contenedorControles;
	private boolean controlesVisibles = true;

	private BroadcastReceiver zonaAsignadaReceiver = new BroadcastReceiver() {
		@Override
		public void onReceive(Context context, Intent intent) {
			// Refrescar la lista de rutas cuando se asigna una zona
			// Asegurarse de ejecutar en el UI thread y que la Activity esté disponible
			if (getActivity() != null && isAdded()) {
				getActivity().runOnUiThread(new Runnable() {
					@Override
					public void run() {
						cargarRutaActual(false);
					}
				});
			}
		}
	};

	@Override
	public void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
	}

	@Override
	public View onCreateView(LayoutInflater inflater, ViewGroup container,
	                          Bundle savedInstanceState) {
		return inflater.inflate(R.layout.activity_rutas_viewer, container, false);
	}

	@Override
	public void onActivityCreated(Bundle savedInstanceState) {
		super.onActivityCreated(savedInstanceState);

		app = (AppConfig) getActivity().getApplicationContext();

		// Inicializar componentes
		listViewRutas = (ListView) getActivity().findViewById(R.id.listViewRutas);
		btnRegenerarRuta = (Button) getActivity().findViewById(R.id.btnRegenerarRuta);
		btnExportarExcel = (Button) getActivity().findViewById(R.id.btnExportarExcel);
		btnGestionarZonas = (Button) getActivity().findViewById(R.id.btnGestionarZonas);
		btnLimpiarCoordenadas = (Button) getActivity().findViewById(R.id.btnLimpiarCoordenadas);
		btnEstadoClientes = (Button) getActivity().findViewById(R.id.btnEstadoClientes);
		btnCiudadBase = (Button) getActivity().findViewById(R.id.btnCiudadBase);
		lblFechaGeneracion = (TextView) getActivity().findViewById(R.id.lblFechaGeneracion);
		lblTotalClientes = (TextView) getActivity().findViewById(R.id.lblTotalClientes);
		spinnerOrdenacion = (android.widget.Spinner) getActivity().findViewById(R.id.spinnerOrdenacion);
		txtBuscador = (android.widget.EditText) getActivity().findViewById(R.id.txtBuscador);
		btnLimpiarBusqueda = (Button) getActivity().findViewById(R.id.btnLimpiarBusqueda);
		btnFiltroFavoritos = (Button) getActivity().findViewById(R.id.btnFiltroFavoritos);
		btnToggleControles = (Button) getActivity().findViewById(R.id.btnToggleControles);
		contenedorControles = getActivity().findViewById(R.id.contenedorControles);

		// Configurar buscador
		if (txtBuscador != null) {
			txtBuscador.addTextChangedListener(new android.text.TextWatcher() {
				@Override
				public void beforeTextChanged(CharSequence s, int start, int count, int after) {
					// No hacer nada
				}

				@Override
				public void onTextChanged(CharSequence s, int start, int before, int count) {
					filtrarRutas(s.toString());
				}

				@Override
				public void afterTextChanged(android.text.Editable s) {
					// No hacer nada
				}
			});
		}

		// Botón limpiar búsqueda
		if (btnLimpiarBusqueda != null) {
			btnLimpiarBusqueda.setOnClickListener(view -> {
				if (txtBuscador != null) {
					txtBuscador.setText("");
				}
			});
		}

		// Botón filtro favoritos
		if (btnFiltroFavoritos != null) {
			btnFiltroFavoritos.setOnClickListener(view -> {
				mostrarSoloFavoritos = !mostrarSoloFavoritos;

				// Actualizar icono del botón
				if (mostrarSoloFavoritos) {
					btnFiltroFavoritos.setText("★");
					btnFiltroFavoritos.setTextColor(0xFFFFC107); // Amarillo/dorado
					btnFiltroFavoritos.setBackgroundColor(0xFFFFF8E1); // Fondo amarillo claro
				} else {
					btnFiltroFavoritos.setText("☆");
					btnFiltroFavoritos.setTextColor(0xFF9E9E9E); // Gris
					btnFiltroFavoritos.setBackgroundColor(0xFFFFFFFF); // Fondo blanco
				}

				// Aplicar filtro manteniendo el texto de búsqueda actual
				filtrarRutas(txtBuscador != null ? txtBuscador.getText().toString() : "");
			});
		}

		// Botón toggle controles (ocultar/mostrar)
		if (btnToggleControles != null) {
			btnToggleControles.setOnClickListener(view -> {
				controlesVisibles = !controlesVisibles;

				if (controlesVisibles) {
					// Mostrar controles
					contenedorControles.setVisibility(View.VISIBLE);
					btnToggleControles.setText("▼ Ocultar controles");
				} else {
					// Ocultar controles
					contenedorControles.setVisibility(View.GONE);
					btnToggleControles.setText("▲ Mostrar controles");
				}
			});
		}

		// Configurar Spinner de ordenación
		if (spinnerOrdenacion != null) {
			String[] opcionesOrdenacion = {
				"Orden de ruta",
				"Nombre (A-Z)",
				"Nombre (Z-A)",
				"Población (A-Z)",
				"Población (Z-A)",
				"Provincia (A-Z)",
				"Provincia (Z-A)",
				"Última visita (reciente primero)",
				"Última visita (antigua primero)"
			};

			android.widget.ArrayAdapter<String> adapterSpinner = new android.widget.ArrayAdapter<>(
				getActivity(),
				android.R.layout.simple_spinner_item,
				opcionesOrdenacion
			);
			adapterSpinner.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
			spinnerOrdenacion.setAdapter(adapterSpinner);

			spinnerOrdenacion.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
				@Override
				public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
					ordenarRutaPor(position);
				}

				@Override
				public void onNothingSelected(android.widget.AdapterView<?> parent) {
					// No hacer nada
				}
			});
		}

		// Header clickable para refrescar
		LinearLayout headerRuta = (LinearLayout) getActivity().findViewById(R.id.headerRuta);
		if (headerRuta != null) {
			headerRuta.setOnClickListener(view -> {
				// Refrescar la lista
				cargarRutaActual(false);
				android.widget.Toast.makeText(getActivity(), "Lista actualizada", android.widget.Toast.LENGTH_SHORT).show();
			});
		}

		// Cargar ruta (sin mostrar mensajes en initialization, ya que pueden causar WindowLeaked)
		cargarRutaActual(false);

		// Botón regenerar con password
		btnRegenerarRuta.setOnClickListener(view -> {
			solicitarPasswordYRegenerar();
		});

		// Botón exportar a Excel
		if (btnExportarExcel != null) {
			btnExportarExcel.setOnClickListener(view -> {
				exportarRutaAExcel();
			});
		}

		// Botón gestionar zonas
		if (btnGestionarZonas != null) {
			btnGestionarZonas.setOnClickListener(view -> {
				abrirGestionZonas();
			});
		}

		// Botón limpiar coordenadas (solo visible en debug/testing)
		if (btnLimpiarCoordenadas != null) {
			btnLimpiarCoordenadas.setOnClickListener(view -> {
				limpiarCoordenadasYRegeocordificar();
			});
		}

		// Botón estado clientes
		if (btnEstadoClientes != null) {
			btnEstadoClientes.setOnClickListener(view -> {
				abrirEstadoClientes();
			});
		}

		// Botón ciudad base
		if (btnCiudadBase != null) {
			btnCiudadBase.setOnClickListener(view -> {
				modificarCiudadBase();
			});
		}

		// Inicializar mapa
		mapContainer = getActivity().findViewById(R.id.mapContainer);
		btnToggleMapa = (Button) getActivity().findViewById(R.id.btnToggleMapa);

		if (btnToggleMapa != null) {
			btnToggleMapa.setOnClickListener(view -> {
				toggleMapa();
			});
		}

		// Obtener el fragmento del mapa
		SupportMapFragment mapFragment = (SupportMapFragment) getChildFragmentManager().findFragmentById(R.id.mapFragment);
		if (mapFragment != null) {
			mapFragment.getMapAsync(new OnMapReadyCallback() {
				@Override
				public void onMapReady(GoogleMap map) {
					googleMap = map;
					// Configurar el mapa
					googleMap.getUiSettings().setZoomControlsEnabled(true);
					googleMap.getUiSettings().setZoomGesturesEnabled(true);
					googleMap.getUiSettings().setScrollGesturesEnabled(true);
					// Si ya hay una ruta cargada, dibujarla
					if (rutaActual != null && !rutaActual.isEmpty()) {
						dibujarRutaEnMapa();
					}
				}
			});
		}
	}

	private void cargarRutaActual() {
		cargarRutaActual(true);
	}

	private void cargarRutaActual(boolean mostrarMensajes) {
		try {
			RutaGenerada ruta = Factory.build(RutaGenerada.class, app);
			rutaActual = ruta.getRutaCurrentWeek();

			android.util.Log.d("RutasViewerFragment", "rutaActual cargada con " + (rutaActual != null ? rutaActual.size() : 0) + " clientes");

			if (rutaActual == null || rutaActual.isEmpty()) {
				if (mostrarMensajes) {
					app.getMessageBox().Show("Rutas",
						"No hay ruta generada para esta semana",
						getActivity(), MessageBoxType.Information);
				}
				return;
			}

			// Ordenar por OrdenVisita para asegurar que aparezcan en el orden correcto
			java.util.Collections.sort(rutaActual, new java.util.Comparator<RutaGenerada>() {
				@Override
				public int compare(RutaGenerada o1, RutaGenerada o2) {
					return Integer.compare(o1.OrdenVisita, o2.OrdenVisita);
				}
			});

			// Actualizar UI
			SimpleDateFormat formatter = new SimpleDateFormat("dd/MM/yyyy");
			lblFechaGeneracion.setText("Generada: " + formatter.format(rutaActual.get(0).FechaGeneracion));
			lblTotalClientes.setText("Total clientes: " + rutaActual.size());

			// Contar zonas únicas en la ruta
			java.util.HashSet<Long> zonasUnicas = new java.util.HashSet<>();
			try {
				Cliente clienteModel = Factory.build(Cliente.class, app);
				for (RutaGenerada r : rutaActual) {
					Long idZona = clienteModel.getIdZona(r.CodigoCliente);
					if (idZona != null) {
						zonasUnicas.add(idZona);
					}
				}
			} catch (Exception e) {
				android.util.Log.w("RutasViewerFragment", "Error contando zonas: " + e.getMessage());
			}

			// Mostrar cantidad de zonas si hay más de 1
			if (zonasUnicas.size() > 1) {
				lblTotalClientes.setText("Total clientes: " + rutaActual.size() + " (" + zonasUnicas.size() + " zonas)");
			}

			// Verificar si hay clientes sin geocodificar
			verificarClientesSinGeocoding();

			// Inicializar lista filtrada con todos los clientes
			rutaFiltrada = new ArrayList<>(rutaActual);

			// Adapter personalizado
			adapter = new RutaAdapter(getActivity(), rutaFiltrada);
			// Limpiar adaptador anterior
		if (listViewRutas.getAdapter() != null) {
			listViewRutas.setAdapter(null);
		}
		listViewRutas.setAdapter(adapter);

			// Restaurar posición guardada (bookmark)
			restaurarPosicionGuardada();

			// Habilitar drag & drop en el ListView
			configurarDragAndDrop();

		} catch (Exception e) {
			app.getMessageBox().Show("Error",
				"Error cargando ruta: " + e.getMessage(),
				getActivity(), MessageBoxType.Error);
		}
	}

	private void verificarClientesSinGeocoding() {
		try {
			Cliente cliente = Factory.build(Cliente.class, app);
			int clientesSinGeocoding = cliente.contarClientesSinGeocoding();

			if (clientesSinGeocoding > 0) {
				android.util.Log.i("RutasViewerFragment", "Hay " + clientesSinGeocoding +
					" cliente(s) activo(s) sin geocodificación. Se incluirán en la ruta cuando se geocodifiquen.");
			}
		} catch (Exception e) {
			android.util.Log.w("RutasViewerFragment", "Error verificando clientes sin geocoding: " + e.getMessage());
		}
	}

	private void solicitarPasswordYRegenerar() {
		String password = app.getMessageBox().InputBox("Regenerar Ruta",
			"Introduzca la contraseña de manager", getActivity());

		if (password == null || password.isEmpty()) {
			return;
		}

		if (password.equals(ConstantsTypes.MANAGER_PASSWORD)) {
			regenerarRuta();
		} else {
			app.getMessageBox().Show("Error",
				"La contraseña introducida no es correcta",
				getActivity(), MessageBoxType.Error);
		}
	}

	private void limpiarCoordenadasYRegeocordificar() {
		// Confirmar con el usuario
		boolean confirm = app.getMessageBox().ShowWithResult("Limpiar Coordenadas",
			"¿Deseas limpiar todas las coordenadas geocodificadas?\n\n" +
			"Se borrarán las coordenadas de todos los clientes y se re-geocodificarán en la próxima sincronización.",
			getActivity(), MessageBoxType.Information);

		if (!confirm) {
			return;
		}

		// Mostrar progress dialog
		final ProgressDialog progressDialog = new ProgressDialog(getActivity());
		progressDialog.setMessage("Limpiando coordenadas...");
		progressDialog.setCancelable(false);
		progressDialog.show();

		// Ejecutar en background
		new Thread(() -> {
			try {
				// Limpiar coordenadas
				net.ifeu.edicards.Services.Geocoding.OpenRouteServiceGeocodingStrategy.forceReGeocoding(getActivity());

				getActivity().runOnUiThread(() -> {
					progressDialog.dismiss();
					app.getMessageBox().Show("Éxito",
						"Coordenadas limpiadas correctamente.\n\n" +
						"En la próxima sincronización se re-geocodificarán todos los clientes.",
						getActivity(), MessageBoxType.Ok);
				});

			} catch (Exception e) {
				getActivity().runOnUiThread(() -> {
					progressDialog.dismiss();
					app.getMessageBox().Show("Error",
						"Error limpiando coordenadas: " + e.getMessage(),
						getActivity(), MessageBoxType.Error);
				});
			}
		}).start();
	}

	private void regenerarRuta() {
		// Mostrar progress dialog
		final ProgressDialog progressDialog = new ProgressDialog(getActivity());
		progressDialog.setMessage("Generando nueva ruta...\nEsto puede tardar 30-60 segundos");
		progressDialog.setCancelable(false);
		progressDialog.show();

		// Ejecutar en background
		new Thread(() -> {
			try {
				// Obtener ciudad base
				CiudadVendedor ciudad = Factory.build(CiudadVendedor.class, app);
				ciudad.load();

				if (ciudad.CiudadBase == null || ciudad.CiudadBase.isEmpty()) {
					getActivity().runOnUiThread(() -> {
						progressDialog.dismiss();
						app.getMessageBox().Show("Error",
							"Ciudad base no configurada",
							getActivity(), MessageBoxType.Error);
					});
					return;
				}

				// Generar ruta con Google Maps Routes API
				RouteGeneratorService service = new RouteGeneratorService();
				String googleMapsApiKey = ConstantsEndpoints.GOOGLE_MAPS_API_KEY;

				if (googleMapsApiKey == null || googleMapsApiKey.isEmpty()) {
					getActivity().runOnUiThread(() -> {
						progressDialog.dismiss();
						app.getMessageBox().Show("Error",
							"Google Maps API Key no está configurada",
							getActivity(), MessageBoxType.Error);
					});
				} else {
					service.generateRouteByZonesAsync(app, ciudad.CiudadBase, new RouteGenerationCallback() {
						@Override
						public void onProgress(String message) {
							getActivity().runOnUiThread(() -> {
								progressDialog.setMessage("Generando ruta: " + message);
							});
						}

						@Override
						public void onRouteGenerated() {
							getActivity().runOnUiThread(() -> {
								progressDialog.dismiss();
								app.getMessageBox().Show("Éxito",
									"Ruta regenerada correctamente con Google Maps",
									getActivity(), MessageBoxType.Ok);
								cargarRutaActual(true);
							});
						}

						@Override
						public void onError(String errorMsg) {
							getActivity().runOnUiThread(() -> {
								progressDialog.dismiss();
								app.getMessageBox().Show("Error",
									"No se pudo regenerar la ruta: " + errorMsg,
									getActivity(), MessageBoxType.Error);
							});
						}
					});
				}

			} catch (Exception e) {
				getActivity().runOnUiThread(() -> {
					progressDialog.dismiss();
					app.getMessageBox().Show("Error",
						"Error: " + e.getMessage(),
						getActivity(), MessageBoxType.Error);
				});
			}
		}).start();
	}

	private void exportarRutaAExcel() {
		if (rutaActual == null || rutaActual.isEmpty()) {
			app.getMessageBox().Show("Error",
				"No hay ruta para exportar",
				getActivity(), MessageBoxType.Error);
			return;
		}

		// Crear copia ordenada por OrdenVisita para exportar
		ArrayList<RutaGenerada> rutaParaExportar = new ArrayList<>(rutaActual);
		java.util.Collections.sort(rutaParaExportar, new java.util.Comparator<RutaGenerada>() {
			@Override
			public int compare(RutaGenerada o1, RutaGenerada o2) {
				return Integer.compare(o1.OrdenVisita, o2.OrdenVisita);
			}
		});

		// Mostrar progress dialog
		final ProgressDialog progressDialog = new ProgressDialog(getActivity());
		progressDialog.setMessage("Exportando ruta a Excel...");
		progressDialog.setCancelable(false);
		progressDialog.show();

		// Ejecutar en background
		new Thread(() -> {
			try {
				ExportToExcelService exportService = new ExportToExcelService(getActivity());
				String rutaArchivo = exportService.exportRutasToExcel(rutaParaExportar);

				// Actualizar UI en main thread
				getActivity().runOnUiThread(() -> {
					progressDialog.dismiss();

					if (rutaArchivo != null) {
						// Abrir el archivo automáticamente
						abrirArchivoExcel(rutaArchivo);
					} else {
						app.getMessageBox().Show("Error",
							"No se pudo exportar la ruta",
							getActivity(), MessageBoxType.Error);
					}
				});

			} catch (Exception e) {
				getActivity().runOnUiThread(() -> {
					progressDialog.dismiss();
					app.getMessageBox().Show("Error",
						"Error exportando a Excel: " + e.getMessage(),
						getActivity(), MessageBoxType.Error);
				});
			}
		}).start();
	}

	/**
	 * Abre un archivo Excel con la aplicación predeterminada
	 * @param rutaArchivo Ruta completa del archivo Excel
	 */
	private void abrirArchivoExcel(String rutaArchivo) {
		try {
			java.io.File file = new java.io.File(rutaArchivo);

			if (!file.exists()) {
				app.getMessageBox().Show("Error",
					"El archivo no existe: " + rutaArchivo,
					getActivity(), MessageBoxType.Error);
				return;
			}

			// Obtener URI usando FileProvider
			android.net.Uri fileUri = android.support.v4.content.FileProvider.getUriForFile(
				getActivity(),
				getActivity().getPackageName() + ".fileprovider",
				file
			);

			// Crear Intent para abrir el archivo
			android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_VIEW);
			intent.setDataAndType(fileUri, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
			intent.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
			intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);

			// Verificar si hay una app que pueda abrir el archivo
			android.content.pm.PackageManager pm = getActivity().getPackageManager();
			if (intent.resolveActivity(pm) != null) {
				startActivity(intent);

				// Mostrar mensaje de éxito
				android.widget.Toast.makeText(
					getActivity(),
					"Archivo exportado: " + file.getName(),
					android.widget.Toast.LENGTH_LONG
				).show();
			} else {
				// No hay app para abrir Excel, mostrar mensaje con la ruta
				app.getMessageBox().Show("Exportado",
					"No hay ninguna aplicación de Excel instalada.\n\n" +
					"Archivo guardado en:\n" + rutaArchivo,
					getActivity(), MessageBoxType.Ok);
			}

		} catch (Exception e) {
			android.util.Log.e("RutasViewerFragment", "Error abriendo archivo Excel: " + e.getMessage());
			app.getMessageBox().Show("Error",
				"Error abriendo archivo: " + e.getMessage() + "\n\n" +
				"Archivo guardado en:\n" + rutaArchivo,
				getActivity(), MessageBoxType.Error);
		}
	}

	/**
	 * Abre el dialog de gestión de zonas
	 */
	private void abrirGestionZonas() {
		Intent intent = new Intent(getActivity(), ZonasDialog.class);
		startActivity(intent);
	}

	// Adapter personalizado para ListView
	/**
	 * Clase auxiliar para almacenar información de última visita
	 */
	private static class InfoUltimaVisita {
		int dias;
		java.util.Date fecha;

		InfoUltimaVisita(int dias, java.util.Date fecha) {
			this.dias = dias;
			this.fecha = fecha;
		}
	}

	/**
	 * Obtiene información completa de la última visita al cliente
	 * Busca la fecha más reciente entre Depositos y Albaranes
	 * @param codigoCliente Código del cliente
	 * @return InfoUltimaVisita con días y fecha, o null si nunca se ha visitado
	 */
	private InfoUltimaVisita getInfoUltimaVisita(String codigoCliente) {
		try {
			// IMPORTANTE: Depositos usa formato dd/MM/yyyy, Historicos usa MM/dd/yyyy
			SimpleDateFormat formatterDeposito = new SimpleDateFormat("dd/MM/yyyy");
			SimpleDateFormat formatterAlbaran = new SimpleDateFormat("MM/dd/yyyy");
			SimpleDateFormat formatterLog = new SimpleDateFormat("dd/MM/yyyy HH:mm:ss");

			// Buscar última fecha en Depositos y Albaranes usando el modelo
			Cliente clienteModel = Factory.build(Cliente.class, app);

			Long ultimoDepositoMillis = null;
			String fechaDepositoStr = clienteModel.getUltimaFechaDeposito(codigoCliente);
			android.util.Log.d("RutasViewerFragment", "[" + codigoCliente + "] FechaDeposito raw: " + fechaDepositoStr);
			if (fechaDepositoStr != null && !fechaDepositoStr.isEmpty()) {
				try {
					java.util.Date fecha = formatterDeposito.parse(fechaDepositoStr);
					ultimoDepositoMillis = fecha.getTime();
					android.util.Log.d("RutasViewerFragment", "[" + codigoCliente + "] FechaDeposito parseada: " + formatterLog.format(fecha));
				} catch (Exception e) {
					android.util.Log.w("RutasViewerFragment", "[" + codigoCliente + "] Error parseando FechaDeposito: " + fechaDepositoStr + " -> " + e.getMessage());
				}
			}

			Long ultimoAlbaranMillis = null;
			String fechaAlbaranStr = clienteModel.getUltimaFechaAlbaran(codigoCliente);
			android.util.Log.d("RutasViewerFragment", "[" + codigoCliente + "] FechaAlbaran raw: " + fechaAlbaranStr);
			if (fechaAlbaranStr != null && !fechaAlbaranStr.isEmpty()) {
				try {
					java.util.Date fecha = formatterAlbaran.parse(fechaAlbaranStr);
					ultimoAlbaranMillis = fecha.getTime();
					android.util.Log.d("RutasViewerFragment", "[" + codigoCliente + "] FechaAlbaran parseada: " + formatterLog.format(fecha));
				} catch (Exception e) {
					android.util.Log.w("RutasViewerFragment", "[" + codigoCliente + "] Error parseando FechaAlbaran: " + fechaAlbaranStr + " -> " + e.getMessage());
				}
			}

			// Determinar la fecha más reciente
			Long ultimaVisitaMillis = null;
			String origenFecha = "";
			if (ultimoDepositoMillis != null && ultimoAlbaranMillis != null) {
				if (ultimoDepositoMillis > ultimoAlbaranMillis) {
					ultimaVisitaMillis = ultimoDepositoMillis;
					origenFecha = "Deposito";
				} else {
					ultimaVisitaMillis = ultimoAlbaranMillis;
					origenFecha = "Albaran";
				}
			} else if (ultimoDepositoMillis != null) {
				ultimaVisitaMillis = ultimoDepositoMillis;
				origenFecha = "Deposito";
			} else if (ultimoAlbaranMillis != null) {
				ultimaVisitaMillis = ultimoAlbaranMillis;
				origenFecha = "Albaran";
			}

			// Si nunca se ha visitado
			if (ultimaVisitaMillis == null) {
				android.util.Log.d("RutasViewerFragment", "[" + codigoCliente + "] Cliente NUNCA visitado");
				return null;
			}

			// Calcular días transcurridos
			long ahora = System.currentTimeMillis();
			long diferencia = ahora - ultimaVisitaMillis;
			int dias = (int) (diferencia / (1000 * 60 * 60 * 24));

			android.util.Log.d("RutasViewerFragment", "[" + codigoCliente + "] Última visita desde " + origenFecha + ": " +
				formatterLog.format(new java.util.Date(ultimaVisitaMillis)) + " -> " + dias + " días");

			return new InfoUltimaVisita(dias, new java.util.Date(ultimaVisitaMillis));

		} catch (Exception e) {
			android.util.Log.e("RutasViewerFragment", "Error calculando última visita: " + e.getMessage());
			return null;
		}
	}

	/**
	 * Obtiene los días transcurridos desde la última visita al cliente
	 * Busca la fecha más reciente entre Depositos y Albaranes
	 * @param codigoCliente Código del cliente
	 * @return Días desde última visita, o -1 si nunca se ha visitado
	 */
	private int getDiasDesdeUltimaVisita(String codigoCliente) {
		InfoUltimaVisita info = getInfoUltimaVisita(codigoCliente);
		return info != null ? info.dias : -1;
	}

	/**
	 * Obtiene el color de fondo para un item según días desde última visita
	 * @param diasDesdeUltimaVisita Días transcurridos, o -1 si nunca visitado
	 * @return Color en formato ARGB
	 */
	/**
	 * Calcula el color de fondo para un cliente basado en cuartiles de antigüedad de visita
	 *
	 * Sistema de colores:
	 * - Verde: 25% visitados más recientemente
	 * - Naranja claro: Siguiente 25%
	 * - Naranja oscuro: Siguiente 25%
	 * - Rojo oscuro: 25% con más tiempo sin visitar
	 * - Excepción: NULL (nunca visitados) siempre en rojo oscuro
	 */
	private int getColorPorAntiguedadVisita(int diasDesdeUltimaVisita) {
		// EXCEPCIÓN: Clientes nunca visitados (NULL) siempre en rojo oscuro
		if (diasDesdeUltimaVisita < 0) {
			return 0xFFB71C1C; // Rojo oscuro
		}

		// Obtener todos los días de visita de clientes (excluyendo NULL y BASE)
		java.util.List<Integer> diasVisitas = new java.util.ArrayList<>();
		for (RutaGenerada ruta : rutaFiltrada) {
			// Saltar el cliente BASE (OrdenVisita 1)
			// IMPORTANTE: No usar posición, porque puede cambiar con ordenaciones/filtros
			if (ruta.OrdenVisita == 1) continue;

			InfoUltimaVisita info = getInfoUltimaVisita(ruta.CodigoCliente);
			if (info != null && info.dias >= 0) {
				diasVisitas.add(info.dias);
			}
		}

		// Si no hay suficientes datos, usar color neutro
		if (diasVisitas.isEmpty()) {
			return 0xFFBDBDBD; // Gris
		}

		// Ordenar de menor a mayor (más reciente a más antiguo)
		java.util.Collections.sort(diasVisitas);

		// Calcular cuartiles (Q1=25%, Q2=50%, Q3=75%)
		int totalClientes = diasVisitas.size();
		int q1Index = totalClientes / 4;
		int q2Index = totalClientes / 2;
		int q3Index = (3 * totalClientes) / 4;

		int q1 = q1Index < diasVisitas.size() ? diasVisitas.get(q1Index) : 0;
		int q2 = q2Index < diasVisitas.size() ? diasVisitas.get(q2Index) : 0;
		int q3 = q3Index < diasVisitas.size() ? diasVisitas.get(q3Index) : 0;

		// Asignar color según el cuartil
		if (diasDesdeUltimaVisita <= q1) {
			// Primer cuartil (25% más recientes) - Verde
			return 0xFF4CAF50;
		} else if (diasDesdeUltimaVisita <= q2) {
			// Segundo cuartil - Naranja claro
			return 0xFFFFB74D;
		} else if (diasDesdeUltimaVisita <= q3) {
			// Tercer cuartil - Naranja oscuro
			return 0xFFFF9800;
		} else {
			// Cuarto cuartil (25% más antiguos) - Rojo oscuro
			return 0xFFB71C1C;
		}
	}

	private class RutaAdapter extends BaseAdapter {
		private Context context;
		private List<RutaGenerada> rutas;

		// OPTIMIZACIÓN: Cachés para evitar queries SQL repetidas en cada scroll
		private java.util.Map<String, Boolean> cacheFavoritos = new java.util.HashMap<>();
		private java.util.Map<String, InfoUltimaVisita> cacheUltimasVisitas = new java.util.HashMap<>();
		private java.util.Map<String, Cliente.DatosUbicacion> cacheUbicaciones = new java.util.HashMap<>();
		private java.util.Map<Long, String> cacheZonas = new java.util.HashMap<>();

		// OPTIMIZACIÓN: Reutilizar SimpleDateFormat (muy costoso de crear)
		private SimpleDateFormat formatoFechaCompacto = new SimpleDateFormat("dd/MM/yy");

		// OPTIMIZACIÓN: Reutilizar instancias de modelos (Factory.build es costoso)
		private Cliente clienteModelCache;
		private net.ifeu.edicards.DataTier.Zona zonaModelCache;

		// OPTIMIZACIÓN: Cachear cuartiles de antigüedad para evitar recalcular en cada getView()
		private int cuartilQ1 = -1;
		private int cuartilQ2 = -1;
		private int cuartilQ3 = -1;
		private boolean cuartilesCalculados = false;

		// OPTIMIZACIÓN: Listeners reutilizables para evitar crear nuevos en cada scroll
		private android.view.View.OnClickListener listenerMoverArriba = new android.view.View.OnClickListener() {
			@Override
			public void onClick(android.view.View v) {
				int position = (Integer) v.getTag();
				moverRutaArriba(position);
			}
		};

		private android.view.View.OnClickListener listenerMoverAbajo = new android.view.View.OnClickListener() {
			@Override
			public void onClick(android.view.View v) {
				int position = (Integer) v.getTag();
				moverRutaAbajo(position);
			}
		};

		private android.view.View.OnClickListener listenerFavorito = new android.view.View.OnClickListener() {
			@Override
			public void onClick(android.view.View v) {
				String codigoCliente = (String) v.getTag(R.id.txtNombre); // Tag para código cliente
				Boolean esFavorito = (Boolean) v.getTag(R.id.txtDireccion); // Tag para estado actual
				toggleFavorito(codigoCliente, !esFavorito);
			}
		};

		private android.view.View.OnClickListener listenerVerFicha = new android.view.View.OnClickListener() {
			@Override
			public void onClick(android.view.View v) {
				int position = (Integer) v.getTag(R.id.txtOrden); // Tag para posición
				String codigoCliente = (String) v.getTag(R.id.txtNombre); // Tag para código cliente
				guardarPosicionCliente(position);
				Intent intent = new Intent(getActivity(), FichaClienteDialog.class);
				intent.putExtra("codigoCliente", codigoCliente);
				startActivity(intent);
			}
		};

		private android.view.View.OnClickListener listenerFilaCompleta = new android.view.View.OnClickListener() {
			@Override
			public void onClick(android.view.View v) {
				int position = (Integer) v.getTag(R.id.txtOrden); // Tag para posición
				String codigoCliente = (String) v.getTag(R.id.txtNombre); // Tag para código cliente
				guardarPosicionCliente(position);
				Intent intent = new Intent(getActivity(), FichaClienteDialog.class);
				intent.putExtra("codigoCliente", codigoCliente);
				startActivity(intent);
			}
		};

		public RutaAdapter(Context context, List<RutaGenerada> rutas) {
			this.context = context;
			this.rutas = rutas;
			// Inicializar modelos reutilizables
			try {
				this.clienteModelCache = Factory.build(Cliente.class, app);
				this.zonaModelCache = Factory.build(net.ifeu.edicards.DataTier.Zona.class, app);
			} catch (Exception e) {
				android.util.Log.e("RutaAdapter", "Error inicializando modelos cache: " + e.getMessage());
			}
		}

		// Actualizar lista de rutas sin recrear el adapter (mantiene cachés)
		public void actualizarRutas(List<RutaGenerada> nuevasRutas) {
			this.rutas = nuevasRutas;
			notifyDataSetChanged();
		}

		// Invalidar cachés cuando sea necesario
		public void invalidarCaches() {
			cacheFavoritos.clear();
			cacheUltimasVisitas.clear();
			cacheUbicaciones.clear();
			cacheZonas.clear();
			cuartilesCalculados = false;
		}

		// OPTIMIZACIÓN: Calcular percentiles UNA SOLA VEZ al principio
		// Ahora usa porcentajes fijos: 50%, 65%, 80% en lugar de cuartiles
		private void calcularCuartiles() {
			if (cuartilesCalculados) return;

			// Obtener todos los días de visita de clientes (excluyendo NULL y BASE)
			java.util.List<Integer> diasVisitas = new java.util.ArrayList<>();
			for (RutaGenerada ruta : rutas) {
				// Saltar el cliente BASE (OrdenVisita 1)
				if (ruta.OrdenVisita == 1) continue;

				InfoUltimaVisita info = cacheUltimasVisitas.get(ruta.CodigoCliente);
				if (info == null) {
					// Cache miss: calcular y almacenar usando método optimizado del adapter
					info = getInfoUltimaVisitaOptimizada(ruta.CodigoCliente);
					if (info != null) {
						cacheUltimasVisitas.put(ruta.CodigoCliente, info);
					}
				}

				if (info != null && info.dias >= 0) {
					diasVisitas.add(info.dias);
				}
			}

			// Si hay suficientes datos, calcular percentiles: 50%, 65%, 80%
			if (!diasVisitas.isEmpty()) {
				// Ordenar de menor a mayor (más reciente a más antiguo)
				java.util.Collections.sort(diasVisitas);

				// Calcular percentiles (50%, 65%, 80%)
				int totalClientes = diasVisitas.size();
				int p50Index = (int) (totalClientes * 0.50);  // 50%
				int p65Index = (int) (totalClientes * 0.65);  // 65%
				int p80Index = (int) (totalClientes * 0.80);  // 80%

				cuartilQ1 = p50Index < diasVisitas.size() ? diasVisitas.get(p50Index) : 0;
				cuartilQ2 = p65Index < diasVisitas.size() ? diasVisitas.get(p65Index) : 0;
				cuartilQ3 = p80Index < diasVisitas.size() ? diasVisitas.get(p80Index) : 0;

				android.util.Log.d("RutaAdapter", "Percentiles calculados: 50%=" + cuartilQ1 + " días, 65%=" + cuartilQ2 + " días, 80%=" + cuartilQ3 + " días");
			}

			cuartilesCalculados = true;
		}

		// Obtener color según percentiles pre-calculados (50%, 65%, 80%)
		private int getColorPorCuartiles(int diasDesdeUltimaVisita) {
			// EXCEPCIÓN: Clientes nunca visitados (NULL) siempre en rojo oscuro
			if (diasDesdeUltimaVisita < 0) {
				return 0xFFB71C1C; // Rojo oscuro
			}

			// Si no hay percentiles calculados, usar color neutro
			if (!cuartilesCalculados || cuartilQ1 < 0) {
				return 0xFFBDBDBD; // Gris
			}

			// Asignar color según el percentil:
			// - Hasta 50%: Verde suave
			// - Más del 50% hasta 65%: Amarillo claro
			// - Más del 65% hasta 80%: Naranja oscuro
			// - Más del 80%: Rojo
			if (diasDesdeUltimaVisita <= cuartilQ1) {
				// Hasta 50% - Verde suave
				return 0xFF81C784; // Verde suave (#81C784)
			} else if (diasDesdeUltimaVisita <= cuartilQ2) {
				// Más del 50% hasta 65% - Amarillo claro
				return COLOR_VISITA_AMARILLO;
			} else if (diasDesdeUltimaVisita <= cuartilQ3) {
				// Más del 65% hasta 80% - Naranja oscuro
				return COLOR_VISITA_NARANJA_OSCURO;
			} else {
				// Más del 80% - Rojo
				return 0xFFE53935; // Rojo (#E53935)
			}
		}

		// OPTIMIZACIÓN: getInfoUltimaVisita optimizado usando clienteModelCache del adapter
		private InfoUltimaVisita getInfoUltimaVisitaOptimizada(String codigoCliente) {
			try {
				// IMPORTANTE: Depositos usa formato dd/MM/yyyy, Historicos usa MM/dd/yyyy
				SimpleDateFormat formatterDeposito = new SimpleDateFormat("dd/MM/yyyy");
				SimpleDateFormat formatterAlbaran = new SimpleDateFormat("MM/dd/yyyy");

				// OPTIMIZACIÓN: Usar clienteModelCache en vez de Factory.build()
				Long ultimoDepositoMillis = null;
				String fechaDepositoStr = clienteModelCache.getUltimaFechaDeposito(codigoCliente);
				if (fechaDepositoStr != null && !fechaDepositoStr.isEmpty()) {
					try {
						java.util.Date fecha = formatterDeposito.parse(fechaDepositoStr);
						ultimoDepositoMillis = fecha.getTime();
					} catch (Exception e) {
						android.util.Log.w("RutaAdapter", "[" + codigoCliente + "] Error parseando FechaDeposito: " + fechaDepositoStr);
					}
				}

				Long ultimoAlbaranMillis = null;
				String fechaAlbaranStr = clienteModelCache.getUltimaFechaAlbaran(codigoCliente);
				if (fechaAlbaranStr != null && !fechaAlbaranStr.isEmpty()) {
					try {
						java.util.Date fecha = formatterAlbaran.parse(fechaAlbaranStr);
						ultimoAlbaranMillis = fecha.getTime();
					} catch (Exception e) {
						android.util.Log.w("RutaAdapter", "[" + codigoCliente + "] Error parseando FechaAlbaran: " + fechaAlbaranStr);
					}
				}

				// Determinar la fecha más reciente
				Long ultimaVisitaMillis = null;
				if (ultimoDepositoMillis != null && ultimoAlbaranMillis != null) {
					ultimaVisitaMillis = Math.max(ultimoDepositoMillis, ultimoAlbaranMillis);
				} else if (ultimoDepositoMillis != null) {
					ultimaVisitaMillis = ultimoDepositoMillis;
				} else if (ultimoAlbaranMillis != null) {
					ultimaVisitaMillis = ultimoAlbaranMillis;
				}

				// Si nunca se ha visitado
				if (ultimaVisitaMillis == null) {
					return null;
				}

				// Calcular días transcurridos
				long ahora = System.currentTimeMillis();
				long diferencia = ahora - ultimaVisitaMillis;
				int dias = (int) (diferencia / (1000 * 60 * 60 * 24));

				return new InfoUltimaVisita(dias, new java.util.Date(ultimaVisitaMillis));

			} catch (Exception e) {
				android.util.Log.e("RutaAdapter", "Error calculando última visita: " + e.getMessage());
				return null;
			}
		}

		@Override
		public int getCount() {
			int count = rutas != null ? rutas.size() : 0;
			android.util.Log.d("RutaAdapter", "getCount() devuelve: " + count);
			return count;
		}

		@Override
		public Object getItem(int position) {
			return rutas.get(position);
		}

		@Override
		public long getItemId(int position) {
			return position;
		}

		// OPTIMIZACIÓN: ViewHolder para evitar findViewById en cada scroll
		private class ViewHolder {
			TextView txtOrden;
			TextView txtNombre;
			TextView txtDireccion;
			TextView txtPoblacion;
			TextView txtDistancia;
			TextView txtZona;
			TextView txtClienteNuevo;
			TextView txtUltimaVisita;
			TextView txtCoordenadas;
			android.widget.Button btnMoverArriba;
			android.widget.Button btnMoverAbajo;
			android.widget.Button btnFavorito;
			android.widget.Button btnVerFicha;
		}

		@Override
		public View getView(int position, View convertView, ViewGroup parent) {
			// OPTIMIZACIÓN CRÍTICA: Calcular cuartiles solo la primera vez
			calcularCuartiles();

			ViewHolder holder;

			// OPTIMIZACIÓN: Reciclar vistas existentes en lugar de inflar cada vez
			if (convertView == null) {
				// Solo inflar si no hay vista reciclada
				LayoutInflater inflater = LayoutInflater.from(context);
				convertView = inflater.inflate(R.layout.item_ruta, parent, false);

				// Crear ViewHolder y cachear referencias
				holder = new ViewHolder();
				holder.txtOrden = convertView.findViewById(R.id.txtOrden);
				holder.txtNombre = convertView.findViewById(R.id.txtNombre);
				holder.txtDireccion = convertView.findViewById(R.id.txtDireccion);
				holder.txtPoblacion = convertView.findViewById(R.id.txtPoblacion);
				holder.txtDistancia = convertView.findViewById(R.id.txtDistancia);
				holder.txtZona = convertView.findViewById(R.id.txtZona);
				holder.txtClienteNuevo = convertView.findViewById(R.id.txtClienteNuevo);
				holder.txtUltimaVisita = convertView.findViewById(R.id.txtUltimaVisita);
				holder.txtCoordenadas = convertView.findViewById(R.id.txtCoordenadas);
				holder.btnMoverArriba = convertView.findViewById(R.id.btnMoverArriba);
				holder.btnMoverAbajo = convertView.findViewById(R.id.btnMoverAbajo);
				holder.btnFavorito = convertView.findViewById(R.id.btnFavorito);
				holder.btnVerFicha = convertView.findViewById(R.id.btnVerFicha);

				convertView.setTag(holder);
			} else {
				// Reusar vista reciclada
				holder = (ViewHolder) convertView.getTag();
			}

			RutaGenerada ruta = rutas.get(position);

			holder.txtOrden.setText(String.valueOf(ruta.OrdenVisita));

			// Configurar botones de reordenación
			final int currentPosition = position;
			// IMPORTANTE: Identificar BASE por OrdenVisita, no por position
			// Cuando se aplican filtros, el BASE puede no estar en position 0
			boolean esClienteBase = (ruta.OrdenVisita == 1); // OrdenVisita 1 es siempre la BASE

			// OPTIMIZACIÓN: Configurar botones de reordenación sin crear listeners nuevos
			// Botón mover arriba - deshabilitado para BASE
			boolean hayItemArribaEsBase = position > 0 && rutas.get(position - 1).OrdenVisita == 1;
			if (esClienteBase || position == 0 || hayItemArribaEsBase) {
				holder.btnMoverArriba.setEnabled(false);
				holder.btnMoverArriba.setAlpha(0.3f);
				holder.btnMoverArriba.setOnClickListener(null);
			} else {
				holder.btnMoverArriba.setEnabled(true);
				holder.btnMoverArriba.setAlpha(1.0f);
				holder.btnMoverArriba.setTag(currentPosition);
				holder.btnMoverArriba.setOnClickListener(listenerMoverArriba);
			}

			// Botón mover abajo - deshabilitado para BASE y para el último
			boolean hayItemAbajoEsBase = position < rutas.size() - 1 && rutas.get(position + 1).OrdenVisita == 1;
			if (esClienteBase || position == rutas.size() - 1 || hayItemAbajoEsBase) {
				holder.btnMoverAbajo.setEnabled(false);
				holder.btnMoverAbajo.setAlpha(0.3f);
				holder.btnMoverAbajo.setOnClickListener(null);
			} else {
				holder.btnMoverAbajo.setEnabled(true);
				holder.btnMoverAbajo.setAlpha(1.0f);
				holder.btnMoverAbajo.setTag(currentPosition);
				holder.btnMoverAbajo.setOnClickListener(listenerMoverAbajo);
			}
			holder.txtNombre.setText(ruta.NombreCliente);
			holder.txtDireccion.setText(ruta.DireccionCliente);

			String poblacionProvincia = "";
			if (ruta.PoblacionCliente != null && !ruta.PoblacionCliente.isEmpty()) {
				poblacionProvincia = ruta.PoblacionCliente;
				if (ruta.ProvinciaCliente != null && !ruta.ProvinciaCliente.isEmpty()) {
					poblacionProvincia += ", " + ruta.ProvinciaCliente;
				}
			}
			holder.txtPoblacion.setText(poblacionProvincia);

			if (ruta.DistanciaEstimada != null && !ruta.DistanciaEstimada.isEmpty()) {
				holder.txtDistancia.setText(ruta.DistanciaEstimada);
			} else {
				holder.txtDistancia.setText("- km");
			}

			// OPTIMIZACIÓN: Obtener datos de ubicación desde caché
			try {
				Cliente.DatosUbicacion ubicacion = cacheUbicaciones.get(ruta.CodigoCliente);
				if (ubicacion == null && clienteModelCache != null) {
					// Cache miss: cargar desde DB usando modelo reutilizable
					ubicacion = clienteModelCache.getDatosUbicacion(ruta.CodigoCliente);
					if (ubicacion != null) {
						cacheUbicaciones.put(ruta.CodigoCliente, ubicacion);
					}
				}

				if (ubicacion != null) {
					// Mostrar coordenadas en formato compacto si existen
					if (ubicacion.latitud != null && ubicacion.longitud != null &&
						ubicacion.latitud != 0 && ubicacion.longitud != 0) {
						// OPTIMIZACIÓN: Evitar String.format costoso
						holder.txtCoordenadas.setText("📍 " + ubicacion.latitud + ", " + ubicacion.longitud);
						holder.txtCoordenadas.setVisibility(android.view.View.VISIBLE);
					} else {
						holder.txtCoordenadas.setVisibility(android.view.View.GONE);
					}

					// Mostrar zona si existe
					if (ubicacion.idZona != null && ubicacion.idZona > 0) {
						// OPTIMIZACIÓN: Usar caché de zonas
						String nombreZona = cacheZonas.get(ubicacion.idZona);
						if (nombreZona == null && zonaModelCache != null) {
							// Cache miss: cargar desde DB usando modelo reutilizable
							if (zonaModelCache.setZonaById(ubicacion.idZona)) {
								nombreZona = zonaModelCache.NombreZona;
								cacheZonas.put(ubicacion.idZona, nombreZona);
							}
						}

						if (nombreZona != null) {
							holder.txtZona.setText(nombreZona);
							holder.txtZona.setVisibility(android.view.View.VISIBLE);
						} else {
							holder.txtZona.setVisibility(android.view.View.GONE);
						}
					} else {
						holder.txtZona.setVisibility(android.view.View.GONE);
					}
				} else {
					holder.txtCoordenadas.setVisibility(android.view.View.GONE);
					holder.txtZona.setVisibility(android.view.View.GONE);
				}
			} catch (Exception e) {
				android.util.Log.w("RutasViewerFragment", "Error obteniendo datos ubicación: " + e.getMessage());
				holder.txtCoordenadas.setVisibility(android.view.View.GONE);
				holder.txtZona.setVisibility(android.view.View.GONE);
			}

			// Mostrar indicador de cliente nuevo si corresponde
			if (ruta.EsClienteNuevo) {
				holder.txtClienteNuevo.setVisibility(android.view.View.VISIBLE);
				android.util.Log.d("RutaAdapter", "Cliente NUEVO mostrado: " + ruta.NombreCliente);
			} else {
				holder.txtClienteNuevo.setVisibility(android.view.View.GONE);
			}

			// OPTIMIZACIÓN: Configurar botón de favorito desde caché
			try {
				Boolean favoritoActual = cacheFavoritos.get(ruta.CodigoCliente);
				if (favoritoActual == null) {
					// Cache miss: cargar desde DB usando modelo reutilizable
					favoritoActual = clienteModelCache.esFavorito(ruta.CodigoCliente);
					cacheFavoritos.put(ruta.CodigoCliente, favoritoActual);
				}

				// Actualizar icono según el estado
				if (favoritoActual) {
					holder.btnFavorito.setText("★"); // Estrella llena
					holder.btnFavorito.setTextColor(0xFFFFC107); // Amarillo/dorado
				} else {
					holder.btnFavorito.setText("☆"); // Estrella vacía
					holder.btnFavorito.setTextColor(0xFF9E9E9E); // Gris
				}

				// OPTIMIZACIÓN: Usar listener reutilizable con tags
				holder.btnFavorito.setTag(R.id.txtNombre, ruta.CodigoCliente);
				holder.btnFavorito.setTag(R.id.txtDireccion, favoritoActual);
				holder.btnFavorito.setOnClickListener(listenerFavorito);

			} catch (Exception e) {
				android.util.Log.w("RutasViewerFragment", "Error leyendo estado favorito: " + e.getMessage());
				holder.btnFavorito.setVisibility(android.view.View.GONE);
			}

			// Si es el cliente BASE (OrdenVisita == 1), no aplicar colores ni mostrar info de visita
			if (esClienteBase) {
				// Cliente BASE: fondo blanco, sin información de visitas
				convertView.setBackgroundColor(0xFFFFFFFF); // Blanco
				holder.txtUltimaVisita.setText("BASE");
				holder.txtUltimaVisita.setTextColor(0xFFFFFFFF);
				holder.txtUltimaVisita.setBackgroundColor(0xFF9E9E9E); // Gris neutro
				holder.txtUltimaVisita.setVisibility(android.view.View.VISIBLE);
			} else {
				// OPTIMIZACIÓN: Clientes normales - obtener info de última visita desde caché
				InfoUltimaVisita infoVisita = cacheUltimasVisitas.get(ruta.CodigoCliente);
				if (infoVisita == null) {
					// Cache miss: calcular y almacenar en caché usando método optimizado
					infoVisita = getInfoUltimaVisitaOptimizada(ruta.CodigoCliente);
					if (infoVisita != null) {
						cacheUltimasVisitas.put(ruta.CodigoCliente, infoVisita);
					}
				}

				int diasDesdeVisita = infoVisita != null ? infoVisita.dias : -1;
				int colorFondo = getColorPorCuartiles(diasDesdeVisita);

				// Aplicar color de fondo con transparencia para mantener legibilidad.
				// Amarillo y naranja usan opacidades distintas para que se distingan bien entre sí y del rojo.
				int alphaFondo;
				if (colorFondo == COLOR_VISITA_AMARILLO) {
					alphaFondo = 0x4D000000;  // ~30%: amarillo claro
				} else if (colorFondo == COLOR_VISITA_NARANJA_OSCURO) {
					alphaFondo = 0x8C000000;  // ~55%: naranja oscuro
				} else {
					alphaFondo = 0x66000000;  // ~40%: resto de colores
				}
				convertView.setBackgroundColor((colorFondo & 0x00FFFFFF) | alphaFondo);

				// Configurar etiqueta de última visita (días + fecha)
				if (infoVisita != null) {
					String textoVisita;
					String fechaStr = formatoFechaCompacto.format(infoVisita.fecha);

					// Texto compacto: días + fecha
					if (diasDesdeVisita == 0) {
						textoVisita = "Hoy " + fechaStr;
					} else if (diasDesdeVisita == 1) {
						textoVisita = "Ayer " + fechaStr;
					} else if (diasDesdeVisita < 30) {
						textoVisita = diasDesdeVisita + "d " + fechaStr;
					} else if (diasDesdeVisita < 365) {
						int meses = diasDesdeVisita / 30;
						textoVisita = meses + "m " + fechaStr;
					} else {
						int años = diasDesdeVisita / 365;
						textoVisita = años + "a " + fechaStr;
					}

					holder.txtUltimaVisita.setText(textoVisita);
					holder.txtUltimaVisita.setBackgroundColor(colorFondo); // Mismo color que el fondo
					// Texto oscuro sobre amarillo para que se lea; blanco en el resto
					holder.txtUltimaVisita.setTextColor(colorFondo == COLOR_VISITA_AMARILLO ? 0xFF212121 : 0xFFFFFFFF);
					holder.txtUltimaVisita.setVisibility(android.view.View.VISIBLE);
				} else {
					// Nunca visitado
					holder.txtUltimaVisita.setText("NUEVO");
					holder.txtUltimaVisita.setTextColor(0xFFFFFFFF);
					holder.txtUltimaVisita.setBackgroundColor(0xFFFF4444); // Rojo intenso
					holder.txtUltimaVisita.setVisibility(android.view.View.VISIBLE);
				}
			}

			// OPTIMIZACIÓN: Configurar botón Ver Ficha con listener reutilizable
			holder.btnVerFicha.setTag(R.id.txtOrden, currentPosition);
			holder.btnVerFicha.setTag(R.id.txtNombre, ruta.CodigoCliente);
			holder.btnVerFicha.setOnClickListener(listenerVerFicha);

			// OPTIMIZACIÓN: Hacer toda la fila clickable con listener reutilizable
			convertView.setTag(R.id.txtOrden, currentPosition);
			convertView.setTag(R.id.txtNombre, ruta.CodigoCliente);
			convertView.setOnClickListener(listenerFilaCompleta);

			// Añadir feedback visual al tocar la fila
			convertView.setClickable(true);
			convertView.setFocusable(true);

			return convertView;
		}
	}

	/**
	 * Mueve una ruta una posición hacia arriba en el orden
	 * El item seleccionado SUBE VISUALMENTE una posición
	 */
	private void moverRutaArriba(int position) {
		if (position <= 0 || rutaFiltrada == null || rutaActual == null) return;

		try {
			// Obtener el item que queremos mover
			RutaGenerada rutaAMover = rutaFiltrada.get(position);

			// Remover de la posición actual en rutaFiltrada
			rutaFiltrada.remove(position);

			// Insertar en la posición anterior (sube visualmente)
			int nuevaPosicion = position - 1;
			rutaFiltrada.add(nuevaPosicion, rutaAMover);

			// RECALCULAR todos los OrdenVisita según la nueva posición en rutaFiltrada
			for (int i = 0; i < rutaFiltrada.size(); i++) {
				RutaGenerada r = rutaFiltrada.get(i);
				r.OrdenVisita = i + 1; // OrdenVisita empieza en 1
				r.update(); // Guardar en BD
			}

			// Sincronizar rutaActual: reordenar por OrdenVisita
			java.util.Collections.sort(rutaActual, (r1, r2) -> Integer.compare(r1.OrdenVisita, r2.OrdenVisita));

			// IMPORTANTE: Forzar el spinner a "Orden de ruta" para que no deshaga los cambios
			if (spinnerOrdenacion != null) {
				spinnerOrdenacion.setSelection(0, false); // false = no dispara el listener
			}

			// OPTIMIZACIÓN: Actualizar lista sin recrear adapter (mantiene cachés)
			adapter.actualizarRutas(rutaFiltrada);

			// MANTENER el scroll en la posición del item movido
			// Usamos post() para ejecutar después de que el ListView se haya actualizado
			final int posicionFinal = nuevaPosicion;
			listViewRutas.post(new Runnable() {
				@Override
				public void run() {
					// Scroll suave a la nueva posición del item
					listViewRutas.smoothScrollToPosition(posicionFinal);
					// Asegurar que el item esté visible
					listViewRutas.setSelection(posicionFinal);
				}
			});

			// Actualizar el mapa si está visible
			if (mostrandoMapa && googleMap != null) {
				dibujarRutaEnMapa();
			}

			android.util.Log.i("RutasViewerFragment", "✓ Ruta movida arriba: " + rutaAMover.NombreCliente +
				" de posición " + (position + 1) + " a " + nuevaPosicion);

		} catch (Exception e) {
			android.util.Log.e("RutasViewerFragment", "Error moviendo ruta arriba: " + e.getMessage());
			android.widget.Toast.makeText(getActivity(),
				"Error al reordenar: " + e.getMessage(),
				android.widget.Toast.LENGTH_SHORT).show();
		}
	}

	/**
	 * Mueve una ruta una posición hacia abajo en el orden
	 * El item seleccionado BAJA VISUALMENTE una posición
	 */
	private void moverRutaAbajo(int position) {
		if (rutaFiltrada == null || rutaActual == null || position >= rutaFiltrada.size() - 1) return;

		try {
			// Obtener el item que queremos mover
			RutaGenerada rutaAMover = rutaFiltrada.get(position);

			// Remover de la posición actual en rutaFiltrada
			rutaFiltrada.remove(position);

			// Insertar en la posición siguiente (baja visualmente)
			int nuevaPosicion = position + 1;
			rutaFiltrada.add(nuevaPosicion, rutaAMover);

			// RECALCULAR todos los OrdenVisita según la nueva posición en rutaFiltrada
			for (int i = 0; i < rutaFiltrada.size(); i++) {
				RutaGenerada r = rutaFiltrada.get(i);
				r.OrdenVisita = i + 1; // OrdenVisita empieza en 1
				r.update(); // Guardar en BD
			}

			// Sincronizar rutaActual: reordenar por OrdenVisita
			java.util.Collections.sort(rutaActual, (r1, r2) -> Integer.compare(r1.OrdenVisita, r2.OrdenVisita));

			// IMPORTANTE: Forzar el spinner a "Orden de ruta" para que no deshaga los cambios
			if (spinnerOrdenacion != null) {
				spinnerOrdenacion.setSelection(0, false); // false = no dispara el listener
			}

			// OPTIMIZACIÓN: Actualizar lista sin recrear adapter (mantiene cachés)
			adapter.actualizarRutas(rutaFiltrada);

			// MANTENER el scroll en la posición del item movido
			// Usamos post() para ejecutar después de que el ListView se haya actualizado
			final int posicionFinal = nuevaPosicion;
			listViewRutas.post(new Runnable() {
				@Override
				public void run() {
					// Scroll suave a la nueva posición del item
					listViewRutas.smoothScrollToPosition(posicionFinal);
					// Asegurar que el item esté visible
					listViewRutas.setSelection(posicionFinal);
				}
			});

			// Actualizar el mapa si está visible
			if (mostrandoMapa && googleMap != null) {
				dibujarRutaEnMapa();
			}

			android.util.Log.i("RutasViewerFragment", "✓ Ruta movida abajo: " + rutaAMover.NombreCliente +
				" de posición " + (position + 1) + " a " + nuevaPosicion);

		} catch (Exception e) {
			android.util.Log.e("RutasViewerFragment", "Error moviendo ruta abajo: " + e.getMessage());
			android.widget.Toast.makeText(getActivity(),
				"Error al reordenar: " + e.getMessage(),
				android.widget.Toast.LENGTH_SHORT).show();
		}
	}

	/**
	 * Cambia el estado de favorito de un cliente
	 */
	private void toggleFavorito(String codigoCliente, boolean nuevoEstado) {
		try {
			Cliente cliente = Factory.build(Cliente.class, app);
			cliente.setEsFavorito(codigoCliente, nuevoEstado);

			// OPTIMIZACIÓN: Invalidar caché de favoritos para este cliente
			if (adapter != null) {
				adapter.cacheFavoritos.remove(codigoCliente);
			}

			// Actualizar la vista
			if (adapter != null) {
				adapter.notifyDataSetChanged();
			}

			String mensaje = nuevoEstado ? "Cliente marcado como favorito" : "Cliente desmarcado como favorito";
			android.widget.Toast.makeText(getActivity(), mensaje, android.widget.Toast.LENGTH_SHORT).show();

			android.util.Log.i("RutasViewerFragment",
				"Cliente " + codigoCliente + " - Favorito: " + nuevoEstado);

		} catch (Exception e) {
			android.util.Log.e("RutasViewerFragment", "Error actualizando favorito: " + e.getMessage());
			android.widget.Toast.makeText(getActivity(),
				"Error al actualizar favorito",
				android.widget.Toast.LENGTH_SHORT).show();
		}
	}

	/**
	 * Filtra la lista de rutas según el texto de búsqueda y el filtro de favoritos
	 * Busca en nombre, dirección, población y provincia
	 */
	private void filtrarRutas(String textoBusqueda) {
		if (rutaActual == null) return;

		// Limpiar lista filtrada
		if (rutaFiltrada == null) {
			rutaFiltrada = new ArrayList<>();
		} else {
			rutaFiltrada.clear();
		}

		String busqueda = (textoBusqueda != null) ? textoBusqueda.toLowerCase().trim() : "";
		boolean hayTextoBusqueda = !busqueda.isEmpty();

		// Crear instancia de Cliente para consultas
		Cliente clienteModel = null;
		try {
			clienteModel = Factory.build(Cliente.class, app);
		} catch (Exception e) {
			android.util.Log.e("RutasViewerFragment", "Error creando modelo Cliente: " + e.getMessage());
			return;
		}

		// Filtrar rutas
		for (RutaGenerada ruta : rutaActual) {
			boolean pasaFiltroFavoritos = true;
			boolean pasaFiltroTexto = true;

			// Aplicar filtro de favoritos si está activo
			if (mostrarSoloFavoritos) {
				pasaFiltroFavoritos = clienteModel.esFavorito(ruta.CodigoCliente);
			}

			// Aplicar filtro de texto si hay búsqueda
			if (hayTextoBusqueda) {
				pasaFiltroTexto =
					(ruta.NombreCliente != null && ruta.NombreCliente.toLowerCase().contains(busqueda)) ||
					(ruta.DireccionCliente != null && ruta.DireccionCliente.toLowerCase().contains(busqueda)) ||
					(ruta.PoblacionCliente != null && ruta.PoblacionCliente.toLowerCase().contains(busqueda)) ||
					(ruta.ProvinciaCliente != null && ruta.ProvinciaCliente.toLowerCase().contains(busqueda)) ||
					(ruta.CodigoCliente != null && ruta.CodigoCliente.toLowerCase().contains(busqueda));
			}

			// Añadir a lista filtrada si pasa ambos filtros
			if (pasaFiltroFavoritos && pasaFiltroTexto) {
				rutaFiltrada.add(ruta);
			}
		}

		// Actualizar contador
		lblTotalClientes.setText("Mostrando: " + rutaFiltrada.size() + " de " + rutaActual.size() + " clientes");

		// OPTIMIZACIÓN: Actualizar lista sin recrear adapter (mantiene cachés)
		adapter.actualizarRutas(rutaFiltrada);

		// Actualizar mapa si está visible
		if (mostrandoMapa && googleMap != null) {
			dibujarRutaEnMapa();
		}
	}

	/**
	 * Ordena la ruta actual según el criterio seleccionado
	 * @param criterio Índice del criterio (0=Orden ruta, 1=Nombre A-Z, 2=Nombre Z-A, etc.)
	 */
	private void ordenarRutaPor(int criterio) {
		if (rutaActual == null || rutaActual.isEmpty()) return;

		try {
			java.util.Collections.sort(rutaActual, (r1, r2) -> {
				switch (criterio) {
					case 0: // Orden de ruta (por OrdenVisita)
						return Integer.compare(r1.OrdenVisita, r2.OrdenVisita);

					case 1: // Nombre (A-Z)
						String nombre1 = r1.NombreCliente != null ? r1.NombreCliente : "";
						String nombre2 = r2.NombreCliente != null ? r2.NombreCliente : "";
						return nombre1.compareToIgnoreCase(nombre2);

					case 2: // Nombre (Z-A)
						String nombreZ1 = r1.NombreCliente != null ? r1.NombreCliente : "";
						String nombreZ2 = r2.NombreCliente != null ? r2.NombreCliente : "";
						return nombreZ2.compareToIgnoreCase(nombreZ1);

					case 3: // Población (A-Z)
						String pob1 = r1.PoblacionCliente != null ? r1.PoblacionCliente : "";
						String pob2 = r2.PoblacionCliente != null ? r2.PoblacionCliente : "";
						return pob1.compareToIgnoreCase(pob2);

					case 4: // Población (Z-A)
						String pobZ1 = r1.PoblacionCliente != null ? r1.PoblacionCliente : "";
						String pobZ2 = r2.PoblacionCliente != null ? r2.PoblacionCliente : "";
						return pobZ2.compareToIgnoreCase(pobZ1);

					case 5: // Provincia (A-Z)
						String prov1 = r1.ProvinciaCliente != null ? r1.ProvinciaCliente : "";
						String prov2 = r2.ProvinciaCliente != null ? r2.ProvinciaCliente : "";
						return prov1.compareToIgnoreCase(prov2);

					case 6: // Provincia (Z-A)
						String provZ1 = r1.ProvinciaCliente != null ? r1.ProvinciaCliente : "";
						String provZ2 = r2.ProvinciaCliente != null ? r2.ProvinciaCliente : "";
						return provZ2.compareToIgnoreCase(provZ1);

					case 7: // Última visita (reciente primero)
						// OPTIMIZACIÓN: Usar caché del adapter para evitar queries SQL repetidas
						InfoUltimaVisita info1 = adapter.cacheUltimasVisitas.get(r1.CodigoCliente);
						if (info1 == null) {
							info1 = getInfoUltimaVisita(r1.CodigoCliente);
							if (info1 != null) adapter.cacheUltimasVisitas.put(r1.CodigoCliente, info1);
						}
						InfoUltimaVisita info2 = adapter.cacheUltimasVisitas.get(r2.CodigoCliente);
						if (info2 == null) {
							info2 = getInfoUltimaVisita(r2.CodigoCliente);
							if (info2 != null) adapter.cacheUltimasVisitas.put(r2.CodigoCliente, info2);
						}
						int dias1 = info1 != null ? info1.dias : Integer.MAX_VALUE;
						int dias2 = info2 != null ? info2.dias : Integer.MAX_VALUE;
						return Integer.compare(dias1, dias2); // Menos días = más reciente

					case 8: // Última visita (antigua primero)
						// OPTIMIZACIÓN: Usar caché del adapter para evitar queries SQL repetidas
						InfoUltimaVisita infoA1 = adapter.cacheUltimasVisitas.get(r1.CodigoCliente);
						if (infoA1 == null) {
							infoA1 = getInfoUltimaVisita(r1.CodigoCliente);
							if (infoA1 != null) adapter.cacheUltimasVisitas.put(r1.CodigoCliente, infoA1);
						}
						InfoUltimaVisita infoA2 = adapter.cacheUltimasVisitas.get(r2.CodigoCliente);
						if (infoA2 == null) {
							infoA2 = getInfoUltimaVisita(r2.CodigoCliente);
							if (infoA2 != null) adapter.cacheUltimasVisitas.put(r2.CodigoCliente, infoA2);
						}
						int diasA1 = infoA1 != null ? infoA1.dias : Integer.MAX_VALUE;
						int diasA2 = infoA2 != null ? infoA2.dias : Integer.MAX_VALUE;
						return Integer.compare(diasA2, diasA1); // Más días = más antigua

					default:
						return 0;
				}
			});

			// Aplicar el filtro actual si existe
			if (txtBuscador != null && txtBuscador.getText().toString().trim().length() > 0) {
				filtrarRutas(txtBuscador.getText().toString());
			} else {
				// Recrear rutaFiltrada con la lista ordenada
				rutaFiltrada = new ArrayList<>(rutaActual);

				// OPTIMIZACIÓN: Actualizar lista sin recrear adapter (mantiene cachés)
				adapter.actualizarRutas(rutaFiltrada);
			}

			// Actualizar el mapa si está visible
			if (mostrandoMapa && googleMap != null) {
				dibujarRutaEnMapa();
			}

			android.util.Log.i("RutasViewerFragment", "Lista ordenada por criterio: " + criterio);

		} catch (Exception e) {
			android.util.Log.e("RutasViewerFragment", "Error ordenando lista: " + e.getMessage());
		}
	}

	/**
	 * Configura el drag & drop para reordenar items en el ListView
	 */
	private void configurarDragAndDrop() {
		listViewRutas.setOnItemLongClickListener(new android.widget.AdapterView.OnItemLongClickListener() {
			@Override
			public boolean onItemLongClick(android.widget.AdapterView<?> parent, android.view.View view, int position, long id) {
				// No permitir drag & drop del cliente BASE (posición 0)
				if (position == 0) {
					android.widget.Toast.makeText(getActivity(),
						"No se puede mover el punto BASE",
						android.widget.Toast.LENGTH_SHORT).show();
					return false;
				}

				// Iniciar drag
				final int dragPosition = position;

				// Crear ClipData con la posición
				android.content.ClipData.Item item = new android.content.ClipData.Item(String.valueOf(dragPosition));
				android.content.ClipData dragData = new android.content.ClipData(
					"rutaPosition",
					new String[] { android.content.ClipDescription.MIMETYPE_TEXT_PLAIN },
					item
				);

				// Crear DragShadowBuilder
				android.view.View.DragShadowBuilder shadowBuilder = new android.view.View.DragShadowBuilder(view);

				// Iniciar drag
				view.startDrag(dragData, shadowBuilder, view, 0);

				// Feedback visual: semi-transparente durante el drag
				view.setAlpha(0.5f);

				return true;
			}
		});

		listViewRutas.setOnDragListener(new android.view.View.OnDragListener() {
			private int dropPosition = -1;
			private android.view.View lastHighlightedView = null;

			@Override
			public boolean onDrag(android.view.View v, android.view.DragEvent event) {
				switch (event.getAction()) {
					case android.view.DragEvent.ACTION_DRAG_STARTED:
						return true;

					case android.view.DragEvent.ACTION_DRAG_ENTERED:
						// El drag entró en el ListView
						return true;

					case android.view.DragEvent.ACTION_DRAG_LOCATION:
						// Actualizar highlight según la posición del drag
						float y = event.getY();
						int position = listViewRutas.pointToPosition(0, (int) y);

						// Limpiar highlight anterior
						if (lastHighlightedView != null) {
							lastHighlightedView.setBackgroundColor(0x00000000); // Transparente
							lastHighlightedView = null;
						}

						// Highlight nuevo item si es válido
						if (position >= 0 && position != 0) { // No permitir drop en BASE
							dropPosition = position;
							android.view.View itemView = getViewByPosition(position, listViewRutas);
							if (itemView != null) {
								itemView.setBackgroundColor(0x4400FF00); // Verde semi-transparente
								lastHighlightedView = itemView;
							}
						}
						return true;

					case android.view.DragEvent.ACTION_DROP:
						// Limpiar highlight
						if (lastHighlightedView != null) {
							lastHighlightedView.setBackgroundColor(0x00000000);
							lastHighlightedView = null;
						}

						// Obtener posición de origen
						android.content.ClipData clipData = event.getClipData();
						if (clipData != null && clipData.getItemCount() > 0) {
							String posStr = clipData.getItemAt(0).getText().toString();
							int fromPosition = Integer.parseInt(posStr);

							// Realizar el drop si la posición es válida
							if (dropPosition >= 0 && dropPosition != 0 && fromPosition != dropPosition) {
								moverItemDragDrop(fromPosition, dropPosition);
							}
						}
						return true;

					case android.view.DragEvent.ACTION_DRAG_ENDED:
						// Limpiar highlight
						if (lastHighlightedView != null) {
							lastHighlightedView.setBackgroundColor(0x00000000);
							lastHighlightedView = null;
						}

						// Restaurar opacidad del item original
						android.view.View draggedView = (android.view.View) event.getLocalState();
						if (draggedView != null) {
							draggedView.setAlpha(1.0f);
						}
						return true;

					default:
						return false;
				}
			}
		});
	}

	/**
	 * Obtiene la vista de un item en el ListView por su posición
	 */
	private android.view.View getViewByPosition(int position, ListView listView) {
		final int firstListItemPosition = listView.getFirstVisiblePosition();
		final int lastListItemPosition = firstListItemPosition + listView.getChildCount() - 1;

		if (position < firstListItemPosition || position > lastListItemPosition) {
			return null;
		}

		final int childIndex = position - firstListItemPosition;
		return listView.getChildAt(childIndex);
	}

	/**
	 * Mueve un item usando drag & drop
	 */
	private void moverItemDragDrop(int fromPosition, int toPosition) {
		if (rutaFiltrada == null || rutaActual == null) return;

		try {
			// Obtener los items involucrados
			RutaGenerada itemAMover = rutaFiltrada.get(fromPosition);
			RutaGenerada itemDestino = rutaFiltrada.get(toPosition);

			// No permitir mover la BASE o mover items hacia/desde la BASE
			if (itemAMover.OrdenVisita == 1 || itemDestino.OrdenVisita == 1) {
				android.widget.Toast.makeText(getActivity(),
					"No se puede mover el punto BASE",
					android.widget.Toast.LENGTH_SHORT).show();
				return;
			}

			// Remover de la posición original
			rutaFiltrada.remove(fromPosition);

			// Insertar en la nueva posición
			rutaFiltrada.add(toPosition, itemAMover);

			// RECALCULAR todos los OrdenVisita según la nueva posición
			for (int i = 0; i < rutaFiltrada.size(); i++) {
				RutaGenerada r = rutaFiltrada.get(i);
				r.OrdenVisita = i + 1; // OrdenVisita empieza en 1
				r.update(); // Guardar en BD
			}

			// Sincronizar rutaActual: reordenar por OrdenVisita
			java.util.Collections.sort(rutaActual, (r1, r2) -> Integer.compare(r1.OrdenVisita, r2.OrdenVisita));

			// Forzar el spinner a "Orden de ruta"
			if (spinnerOrdenacion != null) {
				spinnerOrdenacion.setSelection(0, false);
			}

			// OPTIMIZACIÓN: Actualizar lista sin recrear adapter (mantiene cachés)
			adapter.actualizarRutas(rutaFiltrada);

			// Volver a configurar drag & drop después de actualizar
			configurarDragAndDrop();

			// Scroll a la nueva posición
			final int posicionFinal = toPosition;
			listViewRutas.post(new Runnable() {
				@Override
				public void run() {
					listViewRutas.smoothScrollToPosition(posicionFinal);
					listViewRutas.setSelection(posicionFinal);
				}
			});

			// Actualizar el mapa si está visible
			if (mostrandoMapa && googleMap != null) {
				dibujarRutaEnMapa();
			}

			// Feedback al usuario
			android.widget.Toast.makeText(getActivity(),
				"✓ " + itemAMover.NombreCliente + " movido a posición " + (toPosition + 1),
				android.widget.Toast.LENGTH_SHORT).show();

			android.util.Log.i("RutasViewerFragment", "✓ Drag & Drop: " + itemAMover.NombreCliente +
				" de posición " + (fromPosition + 1) + " a " + (toPosition + 1));

		} catch (Exception e) {
			android.util.Log.e("RutasViewerFragment", "Error en drag & drop: " + e.getMessage());
			android.widget.Toast.makeText(getActivity(),
				"Error al reordenar",
				android.widget.Toast.LENGTH_SHORT).show();
		}
	}

	/**
	 * Muestra un diálogo con el estado de geocodificación de los clientes
	 */
	private void abrirEstadoClientes() {
		try {
			Intent intent = new Intent(getActivity(), EstadoClientesDialog.class);
			startActivity(intent);
		} catch (Exception e) {
			app.getMessageBox().Show("Error",
				"Error al abrir estado de clientes: " + e.getMessage(),
				getActivity(), MessageBoxType.Error);
			android.util.Log.e("RutasViewerFragment", "Error en abrirEstadoClientes", e);
		}
	}

	/**
	 * Mostrar diálogo para modificar la ciudad base
	 */
	private void modificarCiudadBase() {
		try {
			// Cargar ciudad base actual
			CiudadVendedor ciudadActual = Factory.build(CiudadVendedor.class, app);
			ciudadActual.load();

			// Crear diálogo con campos editables
			android.app.AlertDialog.Builder builder = new android.app.AlertDialog.Builder(getActivity());
			builder.setTitle("Configurar Ciudad Base");

			// Crear layout para el diálogo
			android.widget.LinearLayout layout = new android.widget.LinearLayout(getActivity());
			layout.setOrientation(android.widget.LinearLayout.VERTICAL);
			layout.setPadding(50, 40, 50, 10);

			// Label y campo para Ciudad
			android.widget.TextView lblCiudad = new android.widget.TextView(getActivity());
			lblCiudad.setText("Ciudad:");
			lblCiudad.setTextSize(16);
			lblCiudad.setTextColor(android.graphics.Color.parseColor("#1976D2"));
			lblCiudad.setPadding(0, 0, 0, 8);
			layout.addView(lblCiudad);

			final android.widget.EditText inputCiudad = new android.widget.EditText(getActivity());
			inputCiudad.setText(ciudadActual.CiudadBase != null ? ciudadActual.CiudadBase : "");
			inputCiudad.setHint("Ej: Barcelona, Madrid, Valencia");
			inputCiudad.setSingleLine(true);
			inputCiudad.setPadding(20, 20, 20, 20);
			inputCiudad.setTextColor(android.graphics.Color.BLACK);
			inputCiudad.setHintTextColor(android.graphics.Color.GRAY);
			inputCiudad.setBackgroundColor(android.graphics.Color.WHITE);
			layout.addView(inputCiudad);

			// Espacio
			android.widget.Space space1 = new android.widget.Space(getActivity());
			space1.setMinimumHeight(30);
			layout.addView(space1);

			// Label y campo para Código Postal
			android.widget.TextView lblCodigoPostal = new android.widget.TextView(getActivity());
			lblCodigoPostal.setText("Código Postal:");
			lblCodigoPostal.setTextSize(16);
			lblCodigoPostal.setTextColor(android.graphics.Color.parseColor("#1976D2"));
			lblCodigoPostal.setPadding(0, 0, 0, 8);
			layout.addView(lblCodigoPostal);

			final android.widget.EditText inputCodigoPostal = new android.widget.EditText(getActivity());
			inputCodigoPostal.setText(ciudadActual.CodigoPostal != null ? ciudadActual.CodigoPostal : "");
			inputCodigoPostal.setHint("Ej: 08001, 28001");
			inputCodigoPostal.setSingleLine(true);
			inputCodigoPostal.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
			inputCodigoPostal.setPadding(20, 20, 20, 20);
			inputCodigoPostal.setTextColor(android.graphics.Color.BLACK);
			inputCodigoPostal.setHintTextColor(android.graphics.Color.GRAY);
			inputCodigoPostal.setBackgroundColor(android.graphics.Color.WHITE);
			layout.addView(inputCodigoPostal);

			// Espacio
			android.widget.Space space2 = new android.widget.Space(getActivity());
			space2.setMinimumHeight(20);
			layout.addView(space2);

			// Info actual
			android.widget.TextView lblInfo = new android.widget.TextView(getActivity());
			lblInfo.setText("Ciudad actual: " +
				(ciudadActual.CiudadBase != null ? ciudadActual.CiudadBase : "NO CONFIGURADA") +
				"\nCódigo Postal: " +
				(ciudadActual.CodigoPostal != null ? ciudadActual.CodigoPostal : "NO CONFIGURADO"));
			lblInfo.setTextSize(12);
			lblInfo.setTextColor(android.graphics.Color.parseColor("#757575"));
			lblInfo.setPadding(0, 0, 0, 0);
			layout.addView(lblInfo);

			builder.setView(layout);

			// Botón guardar
			builder.setPositiveButton("Guardar", (dialog, which) -> {
				String nuevaCiudad = inputCiudad.getText().toString().trim();
				String nuevoCP = inputCodigoPostal.getText().toString().trim();

				if (nuevaCiudad.isEmpty()) {
					app.getMessageBox().Show("Error",
						"Debe introducir un nombre de ciudad",
						getActivity(), MessageBoxType.Error);
					return;
				}

				try {
					// Actualizar ciudad base
					ciudadActual.CiudadBase = nuevaCiudad;
					ciudadActual.CodigoPostal = nuevoCP;
					ciudadActual.Usuario = app.getUser().User;

					if (ciudadActual.IdCiudadVendedor > 0) {
						ciudadActual.update();
					} else {
						ciudadActual.save();
					}

					app.getMessageBox().Show("Éxito",
						"Ciudad base actualizada:\n" +
						"Ciudad: " + nuevaCiudad + "\n" +
						"CP: " + (nuevoCP.isEmpty() ? "(sin CP)" : nuevoCP),
						getActivity(), MessageBoxType.Information);

					android.util.Log.i("RutasViewerFragment",
						"Ciudad base actualizada: " + nuevaCiudad + " (" + nuevoCP + ")");

				} catch (Exception e) {
					app.getMessageBox().Show("Error",
						"Error al guardar ciudad base: " + e.getMessage(),
						getActivity(), MessageBoxType.Error);
					android.util.Log.e("RutasViewerFragment", "Error guardando ciudad base", e);
				}
			});

			// Botón cancelar
			builder.setNegativeButton("Cancelar", (dialog, which) -> dialog.cancel());

			builder.show();

		} catch (Exception e) {
			app.getMessageBox().Show("Error",
				"Error al abrir configuración de ciudad base: " + e.getMessage(),
				getActivity(), MessageBoxType.Error);
			android.util.Log.e("RutasViewerFragment", "Error en modificarCiudadBase", e);
		}
	}

	/**
	 * Alternar entre vista de lista y vista de mapa
	 */
	private void toggleMapa() {
		if (mostrandoMapa) {
			// Mostrar lista, ocultar mapa
			listViewRutas.setVisibility(View.VISIBLE);
			mapContainer.setVisibility(View.GONE);
			btnToggleMapa.setText("📍 Ver Mapa");
			mostrandoMapa = false;
		} else {
			// Mostrar mapa, ocultar lista
			listViewRutas.setVisibility(View.GONE);
			mapContainer.setVisibility(View.VISIBLE);
			btnToggleMapa.setText("📋 Ver Lista");
			mostrandoMapa = true;
			// Dibujar la ruta si hay datos y el mapa está listo
			if (googleMap != null && rutaActual != null && !rutaActual.isEmpty()) {
				dibujarRutaEnMapa();
			}
		}
	}

	/**
	 * Dibujar la ruta en el mapa de Google Maps
	 * Usa rutaFiltrada para mostrar solo los clientes visibles actualmente
	 */
	private void dibujarRutaEnMapa() {
		if (googleMap == null || rutaFiltrada == null || rutaFiltrada.isEmpty()) {
			return;
		}

		// Limpiar mapa
		googleMap.clear();

		ArrayList<LatLng> rutaPuntos = new ArrayList<>();
		LatLngBounds.Builder boundsBuilder = new LatLngBounds.Builder();

		// Añadir markers de clientes y construir polyline
		for (int i = 0; i < rutaFiltrada.size(); i++) {
			RutaGenerada ruta = rutaFiltrada.get(i);

			// Intentar obtener coordenadas de la ruta o del cliente
			Double lat = null;
			Double lon = null;

			// Primero intentar desde RutaGenerada
			if (ruta.Latitud != null && !ruta.Latitud.isEmpty() && !ruta.Latitud.equals("NULL")) {
				try {
					lat = Double.parseDouble(ruta.Latitud);
				} catch (NumberFormatException e) {
					// Ignorar
				}
			}

			if (ruta.Longitud != null && !ruta.Longitud.isEmpty() && !ruta.Longitud.equals("NULL")) {
				try {
					lon = Double.parseDouble(ruta.Longitud);
				} catch (NumberFormatException e) {
					// Ignorar
				}
			}

			// Si no hay coordenadas en RutaGenerada, obtenerlas de la tabla Clientes
			if (lat == null || lon == null) {
				try {
					Cliente clienteModel = Factory.build(Cliente.class, app);
					Double[] coords = clienteModel.getCoordenadas(ruta.CodigoCliente);
					if (coords != null) {
						lat = coords[0];
						lon = coords[1];
					}
				} catch (Exception e) {
					// Ignorar errores
				}
			}

			// Si tenemos coordenadas válidas, añadir marker y punto
			if (lat != null && lon != null && lat != 0.0 && lon != 0.0) {
				LatLng posicion = new LatLng(lat, lon);
				rutaPuntos.add(posicion);
				boundsBuilder.include(posicion);

				// Color del marker según orden
				float hue = BitmapDescriptorFactory.HUE_RED;
				if (i == 0) {
					hue = BitmapDescriptorFactory.HUE_GREEN; // Primer cliente en verde
				} else if (i == rutaFiltrada.size() - 1) {
					hue = BitmapDescriptorFactory.HUE_AZURE; // Último cliente en azul celeste (diferente al punto base)
				}

				// Añadir marker con número de orden
				googleMap.addMarker(new MarkerOptions()
					.position(posicion)
					.title("#" + ruta.OrdenVisita + " - " + ruta.NombreCliente)
					.snippet(ruta.DireccionCliente + ", " + ruta.PoblacionCliente)
					.icon(BitmapDescriptorFactory.defaultMarker(hue)));
			} else {
				// Log de depuración para puntos sin coordenadas
				android.util.Log.w("RutasViewerFragment",
					"⚠ Cliente #" + ruta.OrdenVisita + " (" + ruta.CodigoCliente + " - " + ruta.NombreCliente +
					") SIN COORDENADAS VÁLIDAS - lat=" + lat + ", lon=" + lon);
			}
		}

		// Dibujar polyline conectando los puntos
		if (rutaPuntos.size() > 1) {
			googleMap.addPolyline(new PolylineOptions()
				.addAll(rutaPuntos)
				.width(5f)
				.color(0xFF1976D2) // Azul
				.geodesic(true));

			// Ajustar zoom para mostrar toda la ruta
			try {
				LatLngBounds bounds = boundsBuilder.build();
				int padding = 100; // padding en pixels
				googleMap.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, padding));
			} catch (Exception e) {
				// Si falla, centrar en el primer punto
				if (!rutaPuntos.isEmpty()) {
					googleMap.animateCamera(CameraUpdateFactory.newLatLngZoom(rutaPuntos.get(0), 12f));
				}
			}
		} else if (rutaPuntos.size() == 1) {
			// Si solo hay un punto, centrarlo
			googleMap.animateCamera(CameraUpdateFactory.newLatLngZoom(rutaPuntos.get(0), 15f));
		}
	}

	@Override
	public void onResume() {
		super.onResume();
		// Registrar el receiver para escuchar cuando se asigna una zona
		LocalBroadcastManager.getInstance(getActivity()).registerReceiver(
			zonaAsignadaReceiver,
			new IntentFilter(ACTION_ZONA_ASIGNADA)
		);

		// Recargar la ruta al resumir (cuando vuelves del popup de zonas o asignación)
		cargarRutaActual(false);
	}

	@Override
	public void onPause() {
		super.onPause();
		// Desregistrar el receiver
		LocalBroadcastManager.getInstance(getActivity()).unregisterReceiver(zonaAsignadaReceiver);
	}

	/**
	 * Guarda la posición actual del cliente en SharedPreferences como bookmark
	 */
	private void guardarPosicionCliente(int position) {
		try {
			android.content.SharedPreferences prefs = getActivity().getSharedPreferences(
				"RutasPreferences", Context.MODE_PRIVATE);
			android.content.SharedPreferences.Editor editor = prefs.edit();
			editor.putInt("ultima_posicion_ruta", position);
			editor.apply();

			android.util.Log.d("RutasViewerFragment", "Posición guardada: " + position);
		} catch (Exception e) {
			android.util.Log.w("RutasViewerFragment", "Error guardando posición: " + e.getMessage());
		}
	}

	/**
	 * Restaura la posición guardada en el ListView
	 */
	private void restaurarPosicionGuardada() {
		try {
			android.content.SharedPreferences prefs = getActivity().getSharedPreferences(
				"RutasPreferences", Context.MODE_PRIVATE);
			final int posicionGuardada = prefs.getInt("ultima_posicion_ruta", -1);

			android.util.Log.d("RutasViewerFragment", "Intentando restaurar posición: " + posicionGuardada);
			android.util.Log.d("RutasViewerFragment", "rutaFiltrada size: " + (rutaFiltrada != null ? rutaFiltrada.size() : "null"));

			if (posicionGuardada >= 0 && rutaFiltrada != null && posicionGuardada < rutaFiltrada.size()) {
				// Usar postDelayed con un pequeño delay para asegurar que el ListView está completamente renderizado
				listViewRutas.postDelayed(new Runnable() {
					@Override
					public void run() {
						// Posicionar el item guardado al principio de la vista
						listViewRutas.setSelection(posicionGuardada);

						android.util.Log.d("RutasViewerFragment", "Posición restaurada: " + posicionGuardada);

						// Mostrar toast indicando que se restauró la posición
						if (getActivity() != null) {
							android.widget.Toast.makeText(getActivity(),
								"📍 Posición restaurada: Cliente #" + (posicionGuardada + 1),
								android.widget.Toast.LENGTH_SHORT).show();
						}
					}
				}, 300); // Delay de 300ms para asegurar que el ListView está renderizado
			} else {
				android.util.Log.d("RutasViewerFragment", "No se restauró posición - Condiciones no cumplidas");
			}
		} catch (Exception e) {
			android.util.Log.w("RutasViewerFragment", "Error restaurando posición: " + e.getMessage());
		}
	}
}
