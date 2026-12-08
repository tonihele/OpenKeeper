package toniarts.openkeeper.game.event;

/**
 * Creates server event dispatchers for synchronous simulation tests.
 */
public final class ServerEventFixtures {

    private ServerEventFixtures() {
    }

    public static ServerEventDispatcher startedDispatcher() {
        ServerEventDispatcher dispatcher = new ServerEventDispatcher();
        dispatcher.start();
        return dispatcher;
    }
}
