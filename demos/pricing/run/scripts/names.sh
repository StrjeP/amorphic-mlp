# names.sh: sourced by ../demo and gate.sh. What a person would call each address, in the text the commands print.
# The addresses themselves stay in address tables, in JSON and in the records.

# Reads text and writes it with the addresses turned into names: "pkg:amorphic/pricing-calc@1.1?lang=java" becomes
# "Java 1.1". Where the text says which instance answered, "instance (address)", the name says where it runs, since
# the Java service and the module inside the app are the same version.
plain_names() {
  sed -E \
    -e 's#pkg:instance/[^ ()]*host=demo-app[^ ()]* \(pkg:amorphic/pricing-calc@([0-9.]+)\?lang=java\)#Java \1 inside the app#g' \
    -e 's#pkg:instance/java-pricing[^ ()]* \(pkg:amorphic/pricing-calc@([0-9.]+)\?lang=java\)#Java \1 as a service#g' \
    -e 's#pkg:instance/py-pricing[^ ()]* \(pkg:amorphic/pricing-calc@([0-9.]+)\?lang=python\)#Python \1#g' \
    -e 's#pkg:amorphic/pricing-calc@([0-9.*]+)\?lang=python#Python \1#g' \
    -e 's#pkg:amorphic/pricing-calc@([0-9.*]+)\?lang=java#Java \1#g' \
    -e 's#pkg:amorphic/([a-z-]+)@([0-9.*]+)\?lang=[a-z]+#\1 \2#g' \
    -e 's#pkg:amorphic/pricing-calc@([0-9.]+)#version \1 of the specification#g' \
    -e 's#pkg:catalogue/workshop#the workshop#g' \
    -e 's#pkg:catalogue/published#the published catalogue#g' \
    -e 's#pkg:(outcome|instance)/##g'
}
