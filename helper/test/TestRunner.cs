using System;
using System.Collections.Generic;
using System.Linq;
using System.Reflection;

namespace MusicBridge.SmtcHelper.Test
{
    [AttributeUsage(AttributeTargets.Method)]
    internal sealed class TestAttribute : Attribute
    {
    }

    /// <summary>
    /// Runs every static method marked with [Test]. The compiler that is part of Windows comes without a test
    /// framework, and this is all these tests need.
    /// </summary>
    internal static class TestRunner
    {
        private static int Main()
        {
            int passed = 0;
            var failures = new List<string>();
            foreach (MethodInfo method in typeof(TestRunner).Assembly.GetTypes()
                .SelectMany(type => type.GetMethods(BindingFlags.Static | BindingFlags.NonPublic | BindingFlags.Public))
                .Where(method => method.IsDefined(typeof(TestAttribute), false)))
            {
                try
                {
                    method.Invoke(null, null);
                    passed++;
                }
                catch (TargetInvocationException exception)
                {
                    failures.Add("FAILED " + method.DeclaringType.Name + "." + method.Name + ": "
                        + exception.InnerException);
                }
            }
            failures.ForEach(Console.WriteLine);
            Console.WriteLine("Helper tests: " + passed + " passed, " + failures.Count + " failed");
            return failures.Count == 0 && passed > 0 ? 0 : 1;
        }
    }

    internal static class Check
    {
        internal static void Equal<T>(T expected, T actual)
        {
            if (!EqualityComparer<T>.Default.Equals(expected, actual))
            {
                throw new InvalidOperationException("expected <" + expected + "> but was <" + actual + ">");
            }
        }

        internal static void True(bool condition, string message)
        {
            if (!condition)
            {
                throw new InvalidOperationException(message);
            }
        }

        internal static void Fails(string code, Action action)
        {
            try
            {
                action();
            }
            catch (HelperException exception)
            {
                Equal(code, exception.Code);
                return;
            }
            throw new InvalidOperationException("expected the error " + code);
        }
    }
}
