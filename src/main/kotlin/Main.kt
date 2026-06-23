package btpos.tf2.popfiledsl.itemattributesgenerator

import btpos.tf2.popfiledsl.itemattributesgenerator.CopyableStringIterator.Companion.immutableIterator
import btpos.tf2.popfiledsl.itemattributesgenerator.Parser.Companion.named
import btpos.tf2.popfiledsl.itemattributesgenerator.Parser.Companion.parse

interface IFoo {
	fun doThing()
}
class FooImpl(): IFoo {
	override fun doThing() {
		println("Hello, world!")
	}
}

class Bar(val foo: IFoo) : IFoo by foo

fun main() {
	val myFoo = Bar(FooImpl())
	myFoo.doThing() // stepping into this works
	
	
	val parseString = "xyz"
	val myParser = Parser.literal('x').named("x parser")
	myParser(parseString.immutableIterator()) // stepping into this does not
}