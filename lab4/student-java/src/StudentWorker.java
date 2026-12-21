import java.util.Arrays;
import java.util.HashMap;

final class StudentWorker {
    final static int MAX_RECORDS = 64;

    static int partition(String category, int partitions) {
        return (category.hashCode() & Integer.MAX_VALUE) % partitions;
    }

    /**
     * Для хорошей строки вернёт массив, для плохой null
     */
    static String[] parse(String row) {
        String[] cols = row.split(",", -1);
        if (cols.length != 4) {
            return null;
        }

        if (Arrays.stream(cols).anyMatch(String::isBlank)) {
            return null;
        }

        try {
            long amount = Long.parseLong(cols[2]);
            if (amount < 0) return null;
        } catch (Exception ex) {
            return null;
        }

        if (!cols[3].equals("PAID")
                && !cols[3].equals("PENDING")
                && !cols[3].equals("CANCELLED")
        ) {
            return null;
        }

        return cols;
    }

    static void map(Broker.Chunk chunk, int partitions, int level, Broker broker) throws Exception {
        for (var row : chunk.rows()) {
            String[] cols = parse(row);

            if (cols == null) {
                broker.dlq(row);
                continue;
            }

            var status = cols[3];
            if (!status.equals("PAID")) {
                continue;
            }

            var order_id = cols[0];
            var category = cols[1];
            long amount = Long.parseLong(cols[2]);

            var p = partition(category, partitions);
            broker.append(p, order_id, category, amount);
        }
        broker.ack(chunk.tag());
    }

    static void reduce(int partition, int level, Broker broker) throws Exception {
        int offset = broker.offset(partition);
        HashMap<String, Long> totalSum = new HashMap<>();

        while (true) {
            var batch = broker.read(partition, offset, MAX_RECORDS);
            if (batch.state() == Broker.State.EOF) break;
            if (batch.state() == Broker.State.WAIT) {
                Thread.sleep(5);
            }

            for (var record : batch.records()) {
                totalSum.merge(record.category(), record.value(), Long::sum);

                offset = record.offset() + 1;
                broker.commit(partition, offset);
            }
        }

        for (var e : totalSum.entrySet()) {
            broker.result(partition, e.getKey(), e.getValue());
        }
    }
}
