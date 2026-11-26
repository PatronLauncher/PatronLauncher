package com.patron.pclient.platform;

/** Günlük kaydı; iletiler slf4j gibi {} yer tutucuları kullanır, son argüman Throwable olabilir. */
public interface Log {
	void info(String message, Object... args);

	void warn(String message, Object... args);

	void error(String message, Object... args);

	void debug(String message, Object... args);

	/** Sürüm katmanı kendi kaydedicisini verene kadar (ve testlerde) standart hataya yazar. */
	Log STDERR = new Log() {
		@Override public void info(String message, Object... args) { print("INFO", message, args); }

		@Override public void warn(String message, Object... args) { print("WARN", message, args); }

		@Override public void error(String message, Object... args) { print("ERROR", message, args); }

		@Override public void debug(String message, Object... args) {}

		private void print(String level, String message, Object... args) {
			StringBuilder b = new StringBuilder("[PClient/").append(level).append("] ");
			int arg = 0;
			for (int i = 0; i < message.length(); i++) {
				if (message.startsWith("{}", i) && arg < args.length) {
					b.append(args[arg++]);
					i++;
				} else b.append(message.charAt(i));
			}
			System.err.println(b);
			if (args.length > 0 && args[args.length - 1] instanceof Throwable) ((Throwable) args[args.length - 1]).printStackTrace();
		}
	};
}
