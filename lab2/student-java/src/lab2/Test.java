package lab2;

public class Test {
    public static void main(String[] args) {

        Scheduler s = new Scheduler();
        s.logging = true;
        Shared<Integer> x = new Shared<>("x", 10);

        s.spawn(() -> {
            x.set(20);
        });

        s.spawn(() -> {
            x.set(5);
        });

        s.run(new Strategies.FirstAlive());


        System.out.println("trace: " + s.traceString());
        System.out.println("log: " + s.log);
        System.out.println("peek: " + x.peek());
    }
}
