package javax.bluetooth; public class UUID { public String v; public UUID(String v, boolean s){ if(v.length()!=32) throw new IllegalArgumentException("uuid len"); this.v=v.toLowerCase(); } }
