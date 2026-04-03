package xml.type.xs;

import java.util.List;

public class TypedFunctionTest extends FunctionTest {
	private List<AbstractType> argumentTypes;
	private AbstractType resultType;

	public TypedFunctionTest(List<AbstractType> argumentTypes,
			AbstractType resultType) {
		this.argumentTypes = argumentTypes;
		this.resultType = resultType;
	}

	public List<AbstractType> getArgumentTypes() {
		return argumentTypes;
	}

	public void setArgumentTypes(List<AbstractType> argumentTypes) {
		this.argumentTypes = argumentTypes;
	}

	public AbstractType getResultType() {
		return resultType;
	}

	public void setResultType(AbstractType resultType) {
		this.resultType = resultType;
	}

	public String toString() {
		StringBuilder b = new StringBuilder();
		b.append("function(");
		String sep = "";
		for (AbstractType tp : argumentTypes) {
			b.append(sep).append(tp);
			sep = ",";
		}
		b.append(") as ").append(resultType);
		return b.toString();
	}
}
