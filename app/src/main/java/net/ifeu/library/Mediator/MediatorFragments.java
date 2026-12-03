package net.ifeu.library.Mediator;

import java.util.ArrayList;
import java.util.List;

public class MediatorFragments {

    final private List<IMediator> receivers = new ArrayList<>();

    public synchronized void addReceiver(IMediator receiver, boolean force) {

        for (IMediator addedReceiver : receivers) {
            if (receiver.equals(addedReceiver)) {
                if (!force)
                    return;
                else
                    this.receivers.remove(addedReceiver);
                break;
            }
        }

        this.receivers.add(receiver);
    }

    /**
     * Da de baja un receptor. Los fragmentos deben llamarlo en onDestroy(): si no, cuando
     * Android destruye y recrea la actividad, la instancia vieja (ya sin contexto) sigue
     * recibiendo eventos y falla con "Fragment ... not attached to a context".
     */
    public synchronized void removeReceiver(IMediator receiver) {
        this.receivers.remove(receiver);
    }

    public void notify(String event, Object payload) {
        // Crear una copia de la lista para evitar ConcurrentModificationException
        // cuando un receiver modifica la lista durante la iteración
        List<IMediator> receiversCopy;
        synchronized (this) {
            receiversCopy = new ArrayList<>(receivers);
        }
        for (IMediator mediator : receiversCopy) {
            // Un fragmento que no está enganchado a una actividad no puede tocar la UI
            // (getResources(), getActivity()...): no le enviamos el evento.
            if (mediator instanceof android.support.v4.app.Fragment
                    && !((android.support.v4.app.Fragment) mediator).isAdded()) {
                android.util.Log.w("MediatorFragments", "Evento " + event + " ignorado para "
                        + mediator.getClass().getSimpleName() + " (fragmento no enganchado)");
                continue;
            }
            mediator.notify(event, payload);
        }
    }
}
